package com.rapid.oms.lane.component;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rapid.oms.lane.constants.LaneConstants;
import com.rapid.oms.lane.dto.LaneDTO;
import com.rapid.oms.lane.model.Lane;
import com.rapid.oms.lane.repository.LaneRepository;
import com.rapid.oms.lane.service.LaneValidationService;
import com.rapid.oms.pipeline.broker.MessageListenerRegistry;
import com.rapid.oms.pipeline.metadata.model.*;
import com.rapid.oms.pipeline.metadata.model.enums.EntityStatus;
import com.rapid.oms.pipeline.metadata.repository.ComponentRepository;
import com.rapid.oms.pipeline.metadata.repository.EntityRepository;
import com.rapid.oms.pipeline.metadata.repository.PipelineRepository;
import com.rapid.oms.pipeline.metadata.service.RuleEvaluationService;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.*;

/**
 * Lane Process Component - Core processing logic for Lane.
 * 
 * Listens to: lane.process.queue
 * 
 * Implements THREE-TIER PROCESSING:
 * 
 * PRE-PROCESS (Enrichment & Validation):
 * - Execute enrichment rules (category = "ENRICHMENT")
 * - Identify if this is a create or update operation
 * - If UPDATE: validate only the fields that are altered
 * - If CREATE: perform full validation
 * - If validation fails: drop to lane.failure.queue and stop pipeline
 * 
 * PROCESS (Persistence):
 * - Check if validation was successful
 * - If lane for facilityId, priority, and organizationId exists: update only changed fields
 * - If not exists: create new record
 * - If persistence fails: drop to lane.failure.queue
 * 
 * POST-PROCESS (Event Emission):
 * - Check if events are configured in the pipeline
 * - If configured: emit event to event queue for Event Handler framework
 * - Update entity tracking with completion status
 */
@Slf4j
@Component
public class LaneProcessComponent {
    
    @Autowired
    private MessageListenerRegistry listenerRegistry;
    
    @Autowired
    private RabbitTemplate rabbitTemplate;
    
    @Autowired
    private EntityRepository entityRepository;
    
    @Autowired
    private PipelineRepository pipelineRepository;
    
    @Autowired
    private LaneRepository laneRepository;
    
    @Autowired
    private LaneValidationService laneValidationService;
    
    @Autowired
    private ObjectMapper objectMapper;
    
    @Autowired
    private ComponentRepository componentRepository;

    @Autowired(required = false)
    private RuleEvaluationService ruleEvaluationService;
    
    @PostConstruct
    public void initialize() {
        // Register this component's message handler
        listenerRegistry.registerListener(LaneConstants.PROCESS_COMPONENT_ID, this::handleLaneProcess);
        log.info("[LaneProcessComponent] Initialized with dynamic message broker listener for queue: {}",
            LaneConstants.PROCESS_QUEUE);
    }
    
    /**
     * Handle incoming lane payloads for processing
     */
    public void handleLaneProcess(Map<String, Object> payload) {
        String laneId = extractLaneId(payload);
        String pipelineId = (String) payload.get("_pipelineId");
        String entityTrackingId = (String) payload.get("_entityTrackingId");
        
        log.info("[LaneProcessComponent] Processing lane: {} in pipeline: {}", laneId, pipelineId);
        
        try {
            // Record stage start
            recordStageStart(entityTrackingId, pipelineId);
            payload.put("_entityType", LaneConstants.ENTITY_TYPE);

            // LAYER 1: PRE-PROCESS - Enrichment and Validation
            PreProcessResult preProcessResult = preProcess(payload, laneId, pipelineId);
            
            if (!preProcessResult.isSuccess()) {
                log.warn("[LaneProcessComponent] Pre-process failed for lane: {}. Routing to failure queue.",
                    laneId);
                routeToFailureQueue(payload, preProcessResult.getErrors(), "PRE_PROCESS_FAILED");
                recordStageCompletion(entityTrackingId, pipelineId, "FAILED", 
                    "Validation failed: " + preProcessResult.getErrors());
                return;
            }
            
            // LAYER 2: PROCESS - Persistence
            ProcessResult processResult = process(payload, laneId, preProcessResult);
            
            if (!processResult.isSuccess()) {
                log.error("[LaneProcessComponent] Process failed for lane: {}. Routing to failure queue.",
                    laneId);
                routeToFailureQueue(payload, Map.of("persistence", processResult.getErrorMessage()), "PROCESS_FAILED");
                recordStageCompletion(entityTrackingId, pipelineId, "FAILED", 
                    "Persistence failed: " + processResult.getErrorMessage());
                return;
            }
            
            // LAYER 3: Route to next pipeline stage (e.g. GenericEventEmitterComponent)
            payload.put("_operation", preProcessResult.isUpdate() ? "update" : "create");
            recordStageCompletion(entityTrackingId, pipelineId, "COMPLETED", null);
            routeToNextPipelineStage(payload, entityTrackingId, pipelineId);

            log.info("[LaneProcessComponent] Successfully processed lane: {} ({})",
                laneId, preProcessResult.isUpdate() ? "UPDATED" : "CREATED");
            
        } catch (Exception e) {
            log.error("[LaneProcessComponent] Error processing lane: {}", laneId, e);
            routeToFailureQueue(payload, Map.of("exception", e.getMessage()), "EXCEPTION");
            recordStageCompletion(entityTrackingId, pipelineId, "FAILED", "Exception: " + e.getMessage());
            updateEntityStatus(entityTrackingId, EntityStatus.FAILED);
        }
    }
    
    /**
     * LAYER 1: PRE-PROCESS
     * - Execute enrichment rules
     * - Identify create vs update
     * - Validate accordingly
     */
    private PreProcessResult preProcess(Map<String, Object> payload, String laneId, String pipelineId) {
        log.info("========== PRE-PROCESS: Enrichment & Validation ==========");
        
        PreProcessResult result = new PreProcessResult();
        
        try {
            // Convert payload to LaneDTO
            LaneDTO laneDTO = objectMapper.convertValue(payload, LaneDTO.class);
            
            // Apply defaults
            laneValidationService.applyDefaults(laneDTO);
            result.setLaneDTO(laneDTO);
            
            // Execute enrichment rules if available
            if (ruleEvaluationService != null) {
                executeEnrichmentRules(payload, pipelineId);
            }
            
            String organizationId = laneDTO.getOrganizationId();
            String facilityId = laneDTO.getFacilityId();
            Integer priority = laneDTO.getPriority();
            
            // Identify if this is create or update based on facilityId, priority, and organizationId
            boolean isUpdate = laneRepository.existsByFacilityIdAndPriorityAndOrganizationId(
                facilityId, priority, organizationId);
            result.setUpdate(isUpdate);
            
            payload.put("_isUpdate", isUpdate);
            log.info("[LaneProcessComponent] Operation type for lane {}: {}", 
                laneId, isUpdate ? "UPDATE" : "CREATE");
            
            Map<String, String> validationErrors;
            
            if (isUpdate) {
                // Get existing lane for partial validation
                Optional<Lane> existingOpt = laneRepository.findByFacilityIdAndPriorityAndOrganizationId(
                    facilityId, priority, organizationId);
                
                if (existingOpt.isEmpty()) {
                    // Edge case: concurrent delete - treat as create
                    log.warn("[LaneProcessComponent] Lane {} not found during update. Treating as create.", 
                        laneId);
                    result.setUpdate(false);
                    validationErrors = laneValidationService.validateFull(laneDTO);
                } else {
                    // Validate only changed fields
                    result.setExistingLane(existingOpt.get());
                    validationErrors = laneValidationService.validatePartial(laneDTO, existingOpt.get());
                }
            } else {
                // Full validation for create
                validationErrors = laneValidationService.validateFull(laneDTO);
            }
            
            if (!validationErrors.isEmpty()) {
                log.warn("[LaneProcessComponent] Validation failed for lane {}: {}", 
                    laneId, validationErrors);
                result.setSuccess(false);
                result.setErrors(validationErrors);
                return result;
            }
            
            result.setSuccess(true);
            payload.put("_validationStatus", "PASSED");
            log.info("[LaneProcessComponent] Validation passed for lane: {}", laneId);
            
        } catch (Exception e) {
            log.error("[LaneProcessComponent] Error in pre-process for lane: {}", laneId, e);
            result.setSuccess(false);
            result.setErrors(Map.of("preProcess", "Pre-process error: " + e.getMessage()));
        }
        
        return result;
    }
    
    /**
     * LAYER 2: PROCESS
     * - Persist lane (create or update)
     */
    private ProcessResult process(Map<String, Object> payload, String laneId, PreProcessResult preProcessResult) {
        log.info("========== PROCESS: Persistence ==========");
        
        ProcessResult result = new ProcessResult();
        
        try {
            LaneDTO laneDTO = preProcessResult.getLaneDTO();
            Lane lane;
            
            if (preProcessResult.isUpdate()) {
                // Update: only update changed fields
                lane = updateLane(preProcessResult.getExistingLane(), laneDTO);
                log.info("[LaneProcessComponent] Updated lane: {}", laneId);
            } else {
                // Create: new lane
                lane = createLane(laneDTO);
                log.info("[LaneProcessComponent] Created lane: {}", lane.getLaneId());
            }
            
            result.setSuccess(true);
            result.setLane(lane);
            
            // Update payload with persisted entity info
            payload.put("_persistedLaneId", lane.getLaneId());
            payload.put("_persistedAt", LocalDateTime.now().toString());
            
        } catch (Exception e) {
            log.error("[LaneProcessComponent] Persistence failed for lane: {}", laneId, e);
            result.setSuccess(false);
            result.setErrorMessage(LaneConstants.ERR_PERSISTENCE_FAILED + ": " + e.getMessage());
        }
        
        return result;
    }
    
    /**
     * Route the payload to the next stage defined in the pipeline configuration.
     *
     * <p>Looks up the stage that follows {@code lane-process} in the pipeline and sends
     * the payload to that component's queue (typically {@code GenericEventEmitterComponent}).
     * If no next stage is configured the entity is marked as COMPLETED here.
     */
    private void routeToNextPipelineStage(Map<String, Object> payload,
                                          String entityTrackingId,
                                          String pipelineId) {
        Optional<PipelineConfiguration> pipelineOpt = pipelineRepository.findByPipelineId(pipelineId);
        if (pipelineOpt.isEmpty()) {
            log.warn("[LaneProcessComponent] Pipeline not found: {}. Marking as COMPLETED.", pipelineId);
            updateEntityStatus(entityTrackingId, EntityStatus.COMPLETED);
            return;
        }

        PipelineConfiguration pipeline = pipelineOpt.get();

        Optional<PipelineStage> currentStageOpt = pipeline.getStages().stream()
                .filter(stage -> LaneConstants.PROCESS_COMPONENT_ID.equals(stage.getComponentId()))
                .findFirst();

        if (currentStageOpt.isEmpty()) {
            log.info("[LaneProcessComponent] Current stage not found in pipeline: {}. Marking as COMPLETED.",
                    pipelineId);
            updateEntityStatus(entityTrackingId, EntityStatus.COMPLETED);
            return;
        }

        int currentOrder = currentStageOpt.get().getOrder();

        Optional<PipelineStage> nextStageOpt = pipeline.getStages().stream()
                .filter(stage -> stage.getOrder() > currentOrder)
                .min(Comparator.comparingInt(PipelineStage::getOrder));

        if (nextStageOpt.isEmpty()) {
            log.info("[LaneProcessComponent] No next stage configured in pipeline: {}. Marking as COMPLETED.",
                    pipelineId);
            updateEntityStatus(entityTrackingId, EntityStatus.COMPLETED);
            return;
        }

        PipelineStage nextStage = nextStageOpt.get();
        String nextComponentId = nextStage.getComponentId();

        String nextQueue = componentRepository.findByComponentId(nextComponentId)
                .map(comp -> {
                    String queue = comp.getQueueName();
                    if (queue == null || queue.isBlank()) queue = comp.getTopicName();
                    return queue;
                })
                .orElse(null);

        if (nextQueue == null || nextQueue.isBlank()) {
            log.warn("[LaneProcessComponent] No queue configured for component: {}. Marking as COMPLETED.",
                    nextComponentId);
            updateEntityStatus(entityTrackingId, EntityStatus.COMPLETED);
            return;
        }

        payload.put("_currentStage", nextStage.getName());
        log.info("[LaneProcessComponent] Routing to next stage '{}' (component: {}) via queue: {}",
                nextStage.getName(), nextComponentId, nextQueue);
        rabbitTemplate.convertAndSend(nextQueue, payload);
        updateEntityStatus(entityTrackingId, EntityStatus.IN_PROGRESS);
    }

    // ========== Helper Methods ==========
    
    private String extractLaneId(Map<String, Object> payload) {
        Object id = payload.get("laneId");
        if (id == null) id = payload.get("id");
        if (id == null) id = payload.get("lane_id");
        return id != null ? id.toString() : "UNKNOWN";
    }
    
    private void executeEnrichmentRules(Map<String, Object> payload, String pipelineId) {
        try {
            // Execute enrichment rules via RuleEvaluationService
            // Use selectApplicableRule to find matching enrichment rules
            Optional<RuleDefinition> enrichmentRule = ruleEvaluationService.selectApplicableRule(
                LaneConstants.MODULE, "ENRICHMENT", "Lane", payload);
            
            enrichmentRule.ifPresent(rule -> {
                log.debug("[LaneProcessComponent] Enrichment rule matched: {}", rule.getName());
                // Apply enrichment actions
                applyEnrichmentActions(payload, rule.getActionsOnSuccess());
            });
        } catch (Exception e) {
            log.warn("[LaneProcessComponent] Error executing enrichment rules: {}", e.getMessage());
            // Continue with processing even if enrichment fails
        }
    }
    
    private void applyEnrichmentActions(Map<String, Object> payload, List<RuleAction> actions) {
        if (actions == null) return;
        
        for (RuleAction action : actions) {
            if ("SET_VALUE".equals(action.getActionType())) {
                Map<String, Object> params = action.getParameters();
                if (params != null) {
                    String field = (String) params.get("field");
                    Object value = params.get("value");
                    if (field != null && value != null) {
                        payload.put(field, value);
                        log.debug("[LaneProcessComponent] Enriched field {}: {}", field, value);
                    }
                }
            }
        }
    }
    
    private Lane createLane(LaneDTO dto) {
        Lane lane = new Lane();
        mapDtoToEntity(dto, lane);
        // Auto-generate laneId if not supplied in the payload
        if (lane.getLaneId() == null || lane.getLaneId().isBlank()) {
            lane.setLaneId(generateLaneId(dto.getFacilityId(), dto.getOrganizationId(), dto.getPriority()));
        }
        lane.setCreatedDate(LocalDateTime.now());
        lane.setLastUpdated(LocalDateTime.now());
        return laneRepository.save(lane);
    }

    /**
     * Generate a deterministic business laneId: LN-{facilityId}-{orgId}-{priority:02d}
     * e.g. LN-WH001-ORG001-01
     */
    private String generateLaneId(String facilityId, String organizationId, Integer priority) {
        String fid = facilityId  != null ? facilityId  : "UNKNOWN";
        String oid = organizationId != null ? organizationId : "UNKNOWN";
        int    pri = priority != null ? priority : 0;
        return String.format("LN-%s-%s-%02d", fid, oid, pri);
    }
    
    private Lane updateLane(Lane existing, LaneDTO dto) {
        // Only update fields that are present in DTO (non-null)
        if (dto.getFacilityId() != null) existing.setFacilityId(dto.getFacilityId());
        if (dto.getOrganizationId() != null) existing.setOrganizationId(dto.getOrganizationId());
        if (dto.getPriority() != null) existing.setPriority(dto.getPriority());
        if (dto.getIsActive() != null) existing.setIsActive(dto.getIsActive());
        if (dto.getCoverageType() != null) existing.setCoverageType(dto.getCoverageType());
        if (dto.getZipRangeStart() != null) existing.setZipRangeStart(dto.getZipRangeStart());
        if (dto.getZipRangeEnd() != null) existing.setZipRangeEnd(dto.getZipRangeEnd());
        if (dto.getZipPrefix() != null) existing.setZipPrefix(dto.getZipPrefix());
        if (dto.getState() != null) existing.setState(dto.getState());
        if (dto.getCountry() != null) existing.setCountry(dto.getCountry());
        if (dto.getCoveragePolygon() != null) existing.setCoveragePolygon(dto.getCoveragePolygon());
        if (dto.getLocation() != null) existing.setLocation(dto.getLocation());
        if (dto.getMaxDistanceMiles() != null) existing.setMaxDistanceMiles(dto.getMaxDistanceMiles());
        if (dto.getTransitOptions() != null) existing.setTransitOptions(dto.getTransitOptions());
        
        existing.setLastUpdated(LocalDateTime.now());
        
        return laneRepository.save(existing);
    }
    
    private void mapDtoToEntity(LaneDTO dto, Lane entity) {
        entity.setLaneId(dto.getLaneId());
        entity.setFacilityId(dto.getFacilityId());
        entity.setOrganizationId(dto.getOrganizationId());
        entity.setPriority(dto.getPriority());
        entity.setIsActive(dto.getIsActive() != null ? dto.getIsActive() : true);
        entity.setCoverageType(dto.getCoverageType());
        entity.setZipRangeStart(dto.getZipRangeStart());
        entity.setZipRangeEnd(dto.getZipRangeEnd());
        entity.setZipPrefix(dto.getZipPrefix());
        entity.setState(dto.getState());
        entity.setCountry(dto.getCountry());
        entity.setCoveragePolygon(dto.getCoveragePolygon());
        entity.setLocation(dto.getLocation());
        entity.setMaxDistanceMiles(dto.getMaxDistanceMiles());
        entity.setTransitOptions(dto.getTransitOptions());
    }
    
    private void routeToFailureQueue(Map<String, Object> payload, Map<String, String> errors, String reason) {
        payload.put("_failureReason", reason);
        payload.put("_validationErrors", errors);
        payload.put("_failedAt", LocalDateTime.now().toString());
        payload.put("_failedComponent", LaneConstants.PROCESS_COMPONENT_ID);
        
        rabbitTemplate.convertAndSend(LaneConstants.FAILURE_QUEUE, payload);
        log.warn("[LaneProcessComponent] Routed to failure queue: {}", reason);
    }
    
    private void recordStageStart(String entityId, String pipelineId) {
        if (entityId == null) return;
        
        entityRepository.findById(entityId).ifPresent(entity -> {
            StageExecutionRecord record = StageExecutionRecord.builder()
                .stageId("PROCESS")
                .stageName("Process")
                .componentId(LaneConstants.PROCESS_COMPONENT_ID)
                .enteredAt(LocalDateTime.now())
                .status("STARTED")
                .retryCount(0)
                .outputs(new HashMap<>())
                .build();
            
            entity.getStageHistory().put("PROCESS", record);
            entity.setCurrentStage("PROCESS");
            entity.setUpdatedAt(LocalDateTime.now());
            entityRepository.save(entity);
        });
    }
    
    private void recordStageCompletion(String entityId, String pipelineId, String status, String errorMessage) {
        if (entityId == null) return;
        
        entityRepository.findById(entityId).ifPresent(entity -> {
            StageExecutionRecord record = entity.getStageHistory().get("PROCESS");
            if (record == null) {
                record = new StageExecutionRecord();
                record.setStageId("PROCESS");
                record.setStageName("Process");
                record.setComponentId(LaneConstants.PROCESS_COMPONENT_ID);
            }
            
            record.setCompletedAt(LocalDateTime.now());
            record.setStatus(status);
            record.setErrorMessage(errorMessage);
            
            entity.getStageHistory().put("PROCESS", record);
            entity.setUpdatedAt(LocalDateTime.now());
            
            // Update pipeline history
            List<PipelineExecution> history = entity.getPipelineHistory();
            if (history != null && !history.isEmpty()) {
                PipelineExecution exec = history.get(history.size() - 1);
                exec.setStatus(status);
                if ("COMPLETED".equals(status) || "FAILED".equals(status)) {
                    exec.setCompletedAt(LocalDateTime.now());
                }
                exec.setErrorMessage(errorMessage);
            }
            
            entityRepository.save(entity);
        });
    }
    
    private void updateEntityStatus(String entityId, EntityStatus status) {
        if (entityId == null) return;
        
        entityRepository.findById(entityId).ifPresent(entity -> {
            entity.setStatus(status);
            entity.setUpdatedAt(LocalDateTime.now());
            entityRepository.save(entity);
        });
    }
    
    // ========== Result Classes ==========
    
    private static class PreProcessResult {
        private boolean success;
        private boolean update;
        private Map<String, String> errors = new HashMap<>();
        private LaneDTO laneDTO;
        private Lane existingLane;
        
        public boolean isSuccess() { return success; }
        public void setSuccess(boolean success) { this.success = success; }
        public boolean isUpdate() { return update; }
        public void setUpdate(boolean update) { this.update = update; }
        public Map<String, String> getErrors() { return errors; }
        public void setErrors(Map<String, String> errors) { this.errors = errors; }
        public LaneDTO getLaneDTO() { return laneDTO; }
        public void setLaneDTO(LaneDTO laneDTO) { this.laneDTO = laneDTO; }
        public Lane getExistingLane() { return existingLane; }
        public void setExistingLane(Lane existingLane) { this.existingLane = existingLane; }
    }
    
    private static class ProcessResult {
        private boolean success;
        private String errorMessage;
        private Lane lane;
        
        public boolean isSuccess() { return success; }
        public void setSuccess(boolean success) { this.success = success; }
        public String getErrorMessage() { return errorMessage; }
        public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
        @SuppressWarnings("unused")
        public Lane getLane() { return lane; }
        public void setLane(Lane lane) { this.lane = lane; }
    }
}
