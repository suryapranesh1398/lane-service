package com.rapid.oms.lane.constants;

/**
 * Constants for Lane Service
 */
public final class LaneConstants {
    
    private LaneConstants() {
        // Prevent instantiation
    }
    
    // Service Information
    public static final String LANE_SERVICE = "lane-service";
    public static final String ENTITY_TYPE = "Lane";
    public static final String MODULE = "LANE";
    
    // API Endpoints
    public static final String PROCESS_LANE = "/api/v1/lanes/process";
    public static final String GET_LANE_ID = "/api/v1/lanes/{laneId}";
    public static final String GET_LANES_ID = "/api/v1/lanes/facility/{facilityId}";
    public static final String FETCH_ALL = "/api/v1/lanes";
    public static final String SEARCH = "/api/v1/lanes/search";
    
    // Queue Names
    public static final String INGEST_QUEUE = "lane.ingest.queue";
    public static final String PROCESS_QUEUE = "lane.process.queue";
    public static final String FAILURE_QUEUE = "lane.failure.queue";
    public static final String DLQ_QUEUE = "lane.dlq.queue";
    public static final String EVENT_QUEUE = "lane.event.queue";
    
    // Component IDs
    public static final String INGEST_COMPONENT_ID = "lane-ingest";
    public static final String PROCESS_COMPONENT_ID = "lane-process";
    
    // Pipeline
    public static final String DEFAULT_PIPELINE = "lane-standard-pipeline";
    
    // Field Names
    public static final String FIELD_LANE_ID = "laneId";
    public static final String FIELD_FACILITY_ID = "facilityId";
    public static final String FIELD_ORGANIZATION_ID = "organizationId";
    public static final String FIELD_IS_ACTIVE = "isActive";
    public static final String FIELD_LAST_UPDATED = "lastUpdated";
    public static final String FIELD_PRIORITY = "priority";
    
    // Error Messages
    public static final String ERR_LANE_NOT_FOUND = "Lane not found";
    public static final String ERR_ORGANIZATION_NOT_FOUND = "Organization not found or inactive";
    public static final String ERR_FACILITY_NOT_FOUND = "Facility not found or inactive";
    public static final String ERR_INVALID_COVERAGE_TYPE = "Coverage type must be one of: ZIP_RANGE, STATE, POLYGON, COUNTRY";
    public static final String ERR_INVALID_ZIP_RANGE = "ZIP_RANGE coverage requires zipRangeStart/zipRangeEnd or zipPrefix";
    public static final String ERR_INVALID_STATE_COVERAGE = "STATE coverage requires valid state codes";
    public static final String ERR_INVALID_COUNTRY_COVERAGE = "COUNTRY coverage requires valid country codes";
    public static final String ERR_INVALID_POLYGON = "POLYGON coverage requires valid coverage polygon";
    public static final String ERR_TRANSIT_OPTIONS_REQUIRED = "At least one transit option is required";
    public static final String ERR_INVALID_CARRIER = "Invalid carrier code";
    public static final String ERR_INVALID_SERVICE_LEVEL = "Invalid service level code";
    public static final String ERR_TRANSIT_CODE_EXISTS = "Transit code already exists";
    public static final String ERR_VALIDATION_FAILED = "Lane validation failed";
    public static final String ERR_PERSISTENCE_FAILED = "Failed to persist lane";
    
    // Success Messages
    public static final String MSG_LANE_CREATED = "Lane created successfully";
    public static final String MSG_LANE_UPDATED = "Lane updated successfully";
    public static final String MSG_LANE_DELETED = "Lane deleted successfully";
    public static final String MSG_PROCESS_QUEUED = "Lane processing request queued successfully";
}
