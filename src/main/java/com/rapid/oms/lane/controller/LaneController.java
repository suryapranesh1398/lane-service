package com.rapid.oms.lane.controller;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rapid.oms.common.dto.APIResponse;
import com.rapid.oms.common.dto.SearchRequest;
import com.rapid.oms.common.dto.SearchResponse;
import com.rapid.oms.lane.constants.LaneConstants;
import com.rapid.oms.lane.constants.LaneInfoId;
import com.rapid.oms.lane.dto.LaneDTO;
import com.rapid.oms.lane.dto.LaneMatchRequest;
import com.rapid.oms.lane.dto.TransitSelectionRequest;
import com.rapid.oms.lane.model.Lane;
import com.rapid.oms.lane.model.TransitOption;
import com.rapid.oms.lane.service.LaneSearchService;
import com.rapid.oms.lane.service.LaneService;
import com.rapid.oms.lane.service.LaneValidationService;
import com.rapid.oms.pipeline.metadata.model.ComponentDefinition;
import com.rapid.oms.pipeline.metadata.repository.ComponentRepository;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Lane REST Controller
 * 
 * Provides APIs for:
 * - processLane: Create/Update lane with validation and async processing
 * - getLane: Get lane by ID and organization
 * - getLanes: Get lanes by facility and organization
 * - fetchAll: Get all active lanes with pagination
 * - searchLane: Advanced search with query, pagination, and projection
 * 
 * Also provides lane matching and transit selection APIs for order fulfillment.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/lanes")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class LaneController {
    
    private final LaneService laneService;
    private final LaneValidationService laneValidationService;
    private final LaneSearchService laneSearchService;
    private final RabbitTemplate rabbitTemplate;
    private final ComponentRepository componentRepository;
    private final ObjectMapper objectMapper;
    
    // ========== Pipeline-Integrated APIs ==========
    
    /**
     * Process Lane - Create or Update
     * 
     * POST /api/v1/lanes/process
     * 
     * Flow:
     * 1. Identify if create or update based on facilityId + priority + organizationId
     * 2. If update: validate only changed fields
     * 3. If create: validate entire payload
     * 4. If validation succeeds: respond with statusURL and drop to ingest queue
     * 5. If validation fails: respond with validation error message
     */
    @PostMapping("/process")
    public ResponseEntity<APIResponse<LaneDTO>> processLane(
            @Valid @RequestBody LaneDTO laneDTO) {
        
        log.info("Processing lane request for facility: {}, priority: {} in org: {}", 
            laneDTO.getFacilityId(), laneDTO.getPriority(), laneDTO.getOrganizationId());
        
        try {
            // Apply defaults
            laneValidationService.applyDefaults(laneDTO);
            
            // Determine if this is create or update based on composite key
            boolean isUpdate = laneService.existsByFacilityIdPriorityAndOrg(
                laneDTO.getFacilityId(), laneDTO.getPriority(), laneDTO.getOrganizationId());
            
            Map<String, String> validationErrors;
            
            if (isUpdate) {
                // Get existing lane for partial validation
                Optional<Lane> existingOpt = laneService.findByFacilityIdPriorityAndOrg(
                    laneDTO.getFacilityId(), laneDTO.getPriority(), laneDTO.getOrganizationId());
                
                if (existingOpt.isPresent()) {
                    validationErrors = laneValidationService.validatePartial(laneDTO, existingOpt.get());
                } else {
                    // Concurrent delete - treat as create
                    validationErrors = laneValidationService.validateFull(laneDTO);
                }
            } else {
                // Full validation for create
                validationErrors = laneValidationService.validateFull(laneDTO);
            }
            
            if (!validationErrors.isEmpty()) {
                log.warn("Validation failed for lane (facility={}, priority={}): {}", 
                    laneDTO.getFacilityId(), laneDTO.getPriority(), validationErrors);
                
                return ResponseEntity
                    .status(HttpStatus.BAD_REQUEST)
                    .body(APIResponse.validationError(
                        LaneConstants.LANE_SERVICE,
                        LaneConstants.PROCESS_LANE,
                        LaneInfoId.VALIDATION_FAILED.getInfoId(),
                        validationErrors
                    ));
            }
            
            // Get ingest queue from component metadata
            String ingestQueue = getIngestQueue();
            
            // Convert to payload and publish to ingest queue
            Map<String, Object> payload = objectMapper.convertValue(
                laneDTO, new TypeReference<Map<String, Object>>() {});
            payload.put("_source", "API");
            payload.put("_isUpdate", isUpdate);
            
            rabbitTemplate.convertAndSend(ingestQueue, payload);
            log.info("Lane (facility={}, priority={}) published to {}", 
                laneDTO.getFacilityId(), laneDTO.getPriority(), ingestQueue);
            
            // Generate status URL using laneId or composite key
            String statusIdentifier = laneDTO.getLaneId() != null ? laneDTO.getLaneId() 
                : laneDTO.getFacilityId() + "-" + laneDTO.getPriority();
            String statusUrl = "/api/v1/lanes/" + statusIdentifier + "/status";
            
            return ResponseEntity
                .status(HttpStatus.ACCEPTED)
                .body(APIResponse.successWithStatusUrl(
                    LaneConstants.LANE_SERVICE,
                    LaneConstants.PROCESS_LANE,
                    LaneInfoId.PROCESS_SUCCESS.getInfoId(),
                    laneDTO,
                    statusUrl,
                    isUpdate ? "Lane update request accepted and queued for processing" 
                             : "Lane create request accepted and queued for processing"
                ));
            
        } catch (Exception e) {
            log.error("Error processing lane for facility: {}", laneDTO.getFacilityId(), e);
            
            return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(APIResponse.error(
                    LaneConstants.LANE_SERVICE,
                    LaneConstants.PROCESS_LANE,
                    LaneInfoId.PROCESS_ERROR.getInfoId(),
                    "Error processing lane: " + e.getMessage()
                ));
        }
    }
    
    /**
     * Get Lane by ID
     * 
     * GET /api/v1/lanes/{laneId}
     * Header: organizationId (required)
     */
    @GetMapping("/{laneId}")
    public ResponseEntity<APIResponse<LaneDTO>> getLane(
            @PathVariable String laneId,
            @RequestHeader("organizationId") String organizationId) {
        
        log.info("Fetching lane: {} for org: {}", laneId, organizationId);
        
        try {
            LaneDTO laneResponse = laneService.getLaneByIdAndOrg(laneId, organizationId);
            
            APIResponse<LaneDTO> apiResponse = APIResponse.success(
                LaneConstants.LANE_SERVICE,
                LaneConstants.GET_LANE_ID,
                LaneInfoId.GET_LANE_SUCCESS.getInfoId(),
                laneResponse
            );
            
            return ResponseEntity.ok(apiResponse);
            
        } catch (IllegalArgumentException e) {
            log.warn("Lane not found: {} in org: {}", laneId, organizationId);
            
            return ResponseEntity
                .status(HttpStatus.NOT_FOUND)
                .body(APIResponse.notFound(
                    LaneConstants.LANE_SERVICE,
                    LaneConstants.GET_LANE_ID,
                    LaneInfoId.NOT_FOUND.getInfoId(),
                    e.getMessage()
                ));
        } catch (Exception e) {
            log.error("Error fetching lane: {}", laneId, e);
            
            return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(APIResponse.error(
                    LaneConstants.LANE_SERVICE,
                    LaneConstants.GET_LANE_ID,
                    LaneInfoId.INTERNAL_ERROR.getInfoId(),
                    "Error fetching lane: " + e.getMessage()
                ));
        }
    }
    
    /**
     * Get Lanes by Facility
     * 
     * GET /api/v1/lanes/facility/{facilityId}
     * Header: organizationId (required)
     */
    @GetMapping("/facility/{facilityId}")
    public ResponseEntity<APIResponse<List<LaneDTO>>> getLanes(
            @PathVariable String facilityId,
            @RequestHeader("organizationId") String organizationId) {
        
        log.info("Fetching lanes for facility: {} in org: {}", facilityId, organizationId);
        
        try {
            List<LaneDTO> lanes = laneService.getLanesByFacilityAndOrg(facilityId, organizationId);
            
            APIResponse<List<LaneDTO>> apiResponse = APIResponse.success(
                LaneConstants.LANE_SERVICE,
                LaneConstants.GET_LANES_ID,
                LaneInfoId.GET_LANES_SUCCESS.getInfoId(),
                lanes
            );
            
            return ResponseEntity.ok(apiResponse);
            
        } catch (Exception e) {
            log.error("Error fetching lanes for facility: {}", facilityId, e);
            
            return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(APIResponse.error(
                    LaneConstants.LANE_SERVICE,
                    LaneConstants.GET_LANES_ID,
                    LaneInfoId.INTERNAL_ERROR.getInfoId(),
                    "Error fetching lanes: " + e.getMessage()
                ));
        }
    }
    
    /**
     * Fetch All Active Lanes
     * 
     * GET /api/v1/lanes
     * Header: organizationId (required)
     * 
     * Returns all active lanes for the org with paginated details.
     * Default sort by lastUpdated date.
     * Mainly for UI.
     */
    @GetMapping
    public ResponseEntity<APIResponse<Page<LaneDTO>>> fetchAll(
            @RequestHeader("organizationId") String organizationId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        
        log.info("Fetching all active lanes for org: {} (page: {}, size: {})", 
            organizationId, page, size);
        
        try {
            Page<LaneDTO> lanes = laneService.getLanesByOrganisationPaged(organizationId, page, size);
            
            return ResponseEntity.ok(APIResponse.success(
                LaneConstants.LANE_SERVICE,
                LaneConstants.FETCH_ALL,
                LaneInfoId.FETCH_ALL_SUCCESS.getInfoId(),
                lanes
            ));
            
        } catch (Exception e) {
            log.error("Error fetching lanes for org: {}", organizationId, e);
            
            return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(APIResponse.error(
                    LaneConstants.LANE_SERVICE,
                    LaneConstants.FETCH_ALL,
                    LaneInfoId.INTERNAL_ERROR.getInfoId(),
                    "Error fetching lanes: " + e.getMessage()
                ));
        }
    }
    
    /**
     * Search Lanes
     * 
     * POST /api/v1/lanes/search
     * Header: organizationId (required)
     * 
     * Generic search with query, pagination, projection, and sorting.
     * 
     * Sample Request:
     * {
     *   "Query": "coverageType = ZIP_RANGE AND isActive = true",
     *   "Size": 100,
     *   "PageNumber": 0,
     *   "Sort": "priority asc, lastUpdated desc",
     *   "Template": { "laneId": null, "facilityId": null, "priority": null }
     * }
     */
    @PostMapping("/search")
    public ResponseEntity<SearchResponse<Map<String, Object>>> searchLane(
            @RequestBody SearchRequest searchRequest,
            @RequestHeader("organizationId") String organizationId) {
        
        log.info("Searching lanes for org: {} with query: {}", 
            organizationId, searchRequest.getQuery());
        
        try {
            SearchResponse<Map<String, Object>> response = laneSearchService.search(
                searchRequest, organizationId);
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Error searching lanes for org: {}", organizationId, e);
            
            return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(SearchResponse.error(
                    "Search failed: " + e.getMessage(),
                    LaneInfoId.SEARCH_ERROR.getInfoId(),
                    e
                ));
        }
    }
    
    // ========== Lane Matching APIs (for Order Fulfillment) ==========
    
    /**
     * Find Matching Lanes
     * 
     * POST /api/v1/lanes/match
     * 
     * Finds lanes that can fulfill a shipment to the specified destination.
     */
    @PostMapping("/match")
    public ResponseEntity<List<Lane>> findMatchingLanes(@Valid @RequestBody LaneMatchRequest request) {
        log.info("Finding matching lanes for request: {}", request);
        
        List<Lane> matchingLanes = laneService.findMatchingLanes(
            request.getFacilityId(),
            request.getDestinationZip(),
            request.getDestinationState(),
            request.getDestinationCountry()
        );
        
        return ResponseEntity.ok(matchingLanes);
    }
    
    /**
     * Select Best Transit Option
     * 
     * POST /api/v1/lanes/transit/select
     * 
     * Selects the best transit option for a shipment.
     */
    @PostMapping("/transit/select")
    public ResponseEntity<TransitOption> selectBestTransit(@Valid @RequestBody TransitSelectionRequest request) {
        log.info("Selecting best transit option for request: {}", request);
        
        return laneService.findBestTransitOption(
            request.getFacilityId(),
            request.getDestinationZip(),
            request.getDestinationState(),
            request.getDestinationCountry()
        )
        .map(ResponseEntity::ok)
        .orElse(ResponseEntity.notFound().build());
    }
    
    /**
     * Get Transit Options for Lane
     * 
     * GET /api/v1/lanes/{id}/transit-options
     */
    @GetMapping("/{id}/transit-options")
    public ResponseEntity<List<TransitOption>> getTransitOptions(@PathVariable String id) {
        log.debug("Getting transit options for lane: {}", id);
        List<TransitOption> transitOptions = laneService.getTransitOptions(id);
        return ResponseEntity.ok(transitOptions);
    }
    
    // ========== Helper Methods ==========
    
    private String getIngestQueue() {
        try {
            ComponentDefinition ingestComponent = componentRepository
                .findByComponentIdAndActiveTrue(LaneConstants.INGEST_COMPONENT_ID)
                .orElse(null);
            
            if (ingestComponent != null && ingestComponent.getQueueName() != null) {
                return ingestComponent.getQueueName();
            }
        } catch (Exception e) {
            log.warn("Could not fetch ingest component from registry, using default queue");
        }
        
        return LaneConstants.INGEST_QUEUE;
    }
}
