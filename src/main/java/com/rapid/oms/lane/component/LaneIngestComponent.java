package com.rapid.oms.lane.component;

import com.rapid.oms.lane.constants.LaneConstants;
import com.rapid.oms.pipeline.broker.MessageListenerRegistry;
import com.rapid.oms.pipeline.component.AbstractIngestComponent;
import com.rapid.oms.pipeline.metadata.model.Entity;
import com.rapid.oms.pipeline.metadata.model.PipelineConfiguration;
import com.rapid.oms.pipeline.metadata.model.PipelineStage;
import com.rapid.oms.pipeline.metadata.repository.ComponentRepository;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.Map;
import java.util.Optional;

/**
 * Lane Ingest Component - Entry point for lane data processing.
 * 
 * PURPOSE:
 * - Listens to lane.ingest.queue for incoming lane payloads
 * - Identifies the pipeline that needs to be chosen for Lane processing
 * - Stamps the pipelineId onto the payload
 * - Moves the entire payload to lane.process.queue
 * 
 * Supports RabbitMQ, Kafka, AWS SQS, Google Pub/Sub without code changes.
 * Broker type and configuration loaded from ComponentDefinition in MongoDB.
 */
@Slf4j
@Component
public class LaneIngestComponent extends AbstractIngestComponent {

    private final MessageListenerRegistry listenerRegistry;
    
    @Autowired
    private ComponentRepository componentRepository;
    
    public LaneIngestComponent(MessageListenerRegistry listenerRegistry) {
        this.listenerRegistry = listenerRegistry;
    }
    
    @PostConstruct
    public void initialize() {
        // Register this component's message handler with the dynamic listener registry
        listenerRegistry.registerListener(LaneConstants.INGEST_COMPONENT_ID, this::handleLaneIngest);
        log.info("[LaneIngestComponent] Initialized with dynamic message broker listener for queue: {}", 
            LaneConstants.INGEST_QUEUE);
    }

    /**
     * Handle incoming lane payloads from any configured message broker.
     */
    public void handleLaneIngest(Map<String, Object> payload) {
        log.info("[LaneIngestComponent] Received lane payload for ingest. LaneId: {}", 
            payload.get("laneId"));
        executeIngest(payload);
    }

    @Override
    protected String getEntityType() { 
        return "Lane"; 
    }
    
    @Override
    protected String getModule() { 
        return LaneConstants.MODULE; 
    }

    @Override
    protected String extractEntityId(Map<String, Object> payload) {
        Object id = payload.get("laneId");
        if (id == null) id = payload.get("id");
        if (id == null) id = payload.get("lane_id");
        return id != null ? id.toString() : "UNKNOWN";
    }

    @Override
    protected String getComponentId() {
        return LaneConstants.INGEST_COMPONENT_ID;
    }

    @Override
    protected String selectDefaultPipeline(Map<String, Object> payload) {
        // Query for default pipeline for this module and entity type
        return pipelineRepository.findByModuleAndEntityTypeAndIsDefaultTrue(
                LaneConstants.MODULE,
                getEntityType())
            .map(PipelineConfiguration::getPipelineId)
            .orElse(LaneConstants.DEFAULT_PIPELINE);
    }

    @Override
    protected String getNextStageRoutingKey(String pipelineId) {
        // Find the next stage in sequence after the current component
        Optional<PipelineConfiguration> pipelineOpt = pipelineRepository.findByPipelineId(pipelineId);
        
        if (!pipelineOpt.isPresent()) {
            log.warn("[LaneIngestComponent] Pipeline not found: {}. Returning process queue as default.", pipelineId);
            return LaneConstants.PROCESS_QUEUE;
        }
        
        PipelineConfiguration pipeline = pipelineOpt.get();
        
        if (pipeline.getStages() == null || pipeline.getStages().isEmpty()) {
            log.warn("[LaneIngestComponent] Pipeline has no stages: {}. Returning process queue as default.", pipelineId);
            return LaneConstants.PROCESS_QUEUE;
        }
        
        // Find current stage by matching componentId
        Optional<PipelineStage> currentStage = pipeline.getStages().stream()
            .filter(stage -> getComponentId().equals(stage.getComponentId()))
            .findFirst();
        
        if (!currentStage.isPresent()) {
            log.warn("[LaneIngestComponent] Current component {} not found in pipeline {}. Returning process queue.", 
                getComponentId(), pipelineId);
            return LaneConstants.PROCESS_QUEUE;
        }
        
        int currentOrder = currentStage.get().getOrder();
        
        // Get the next stage by order
        Optional<PipelineStage> nextStageOpt = pipeline.getStages().stream()
            .filter(stage -> stage.getOrder() > currentOrder)
            .sorted(Comparator.comparingInt(PipelineStage::getOrder))
            .findFirst();
        
        // If no next stage, return process queue as default
        if (!nextStageOpt.isPresent()) {
            log.info("[LaneIngestComponent] No next stage found after order {} in pipeline: {}. " +
                "Returning process queue as default.", currentOrder, pipelineId);
            return LaneConstants.PROCESS_QUEUE;
        }
        
        PipelineStage nextStage = nextStageOpt.get();
        
        // Fetch queue/routing info from the component definition
        String nextComponentId = nextStage.getComponentId();
        Optional<com.rapid.oms.pipeline.metadata.model.ComponentDefinition> componentOpt = 
            componentRepository.findByComponentId(nextComponentId);
        
        if (!componentOpt.isPresent()) {
            log.warn("[LaneIngestComponent] Component definition not found: {}. Returning process queue.", nextComponentId);
            return LaneConstants.PROCESS_QUEUE;
        }
        
        com.rapid.oms.pipeline.metadata.model.ComponentDefinition component = componentOpt.get();
        
        // Return queueName for direct queue routing (RabbitMQ, SQS, etc.)
        // Or topicName for topic-based routing (Kafka, Pub/Sub)
        String queue = component.getQueueName();
        if (queue == null || queue.isEmpty()) {
            queue = component.getTopicName();
        }
        
        if (queue == null || queue.isEmpty()) {
            log.warn("[LaneIngestComponent] Component {} has no queueName or topicName configured. " +
                "Returning process queue.", nextComponentId);
            return LaneConstants.PROCESS_QUEUE;
        }
        
        return queue;
    }

    @Override
    protected String getDlqRoutingKey() { 
        return LaneConstants.DLQ_QUEUE;
    }

    @Override
    protected void customizePayload(Map<String, Object> payload, Entity entity, PipelineConfiguration pipeline) {
        // Add lane-specific tracking info to payload
        payload.put("_laneEntityId", entity.getId());
        payload.put("_validationRequired", true);
        
        // Normalize field names if necessary
        if (payload.containsKey("id") && !payload.containsKey("laneId")) {
            payload.put("laneId", payload.get("id"));
        }
        
        // Extract organizationId for tracking
        Object orgId = payload.get("organizationId");
        if (orgId == null) orgId = payload.get("organisationId");
        if (orgId == null) orgId = payload.get("orgId");
        if (orgId != null) {
            payload.put("_organizationId", orgId.toString());
        }
        
        log.info("[LaneIngestComponent] Customized payload for lane: {} in pipeline: {}", 
            payload.get("laneId"), pipeline.getPipelineId());
    }
}
