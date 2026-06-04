package com.rapid.oms.lane.constants;

import lombok.Getter;

/**
 * Success and Error Info IDs for Lane Service.
 * Used for tracking and logging purposes.
 */
@Getter
public enum LaneInfoId {
    
    // Success IDs (1xxx)
    PROCESS_SUCCESS("LANE1001", "Lane processed successfully"),
    CREATE_SUCCESS("LANE1002", "Lane created successfully"),
    UPDATE_SUCCESS("LANE1003", "Lane updated successfully"),
    GET_LANE_SUCCESS("LANE1004", "Lane retrieved successfully"),
    GET_LANES_SUCCESS("LANE1005", "Lanes retrieved successfully"),
    FETCH_ALL_SUCCESS("LANE1006", "All lanes fetched successfully"),
    SEARCH_SUCCESS("LANE1007", "Lane search completed successfully"),
    DELETE_SUCCESS("LANE1008", "Lane deleted successfully"),
    INGEST_SUCCESS("LANE1009", "Lane ingested successfully"),
    VALIDATION_SUCCESS("LANE1010", "Lane validation passed"),
    EVENT_SUCCESS("LANE1011", "Lane event emitted successfully"),
    
    // Validation Error IDs (2xxx)
    VALIDATION_FAILED("LANE2001", "Lane validation failed"),
    ORG_NOT_FOUND("LANE2002", "Organization not found or inactive"),
    FACILITY_NOT_FOUND("LANE2003", "Facility not found or inactive"),
    INVALID_COVERAGE_TYPE("LANE2004", "Invalid coverage type"),
    INVALID_ZIP_RANGE("LANE2005", "Invalid ZIP range"),
    INVALID_STATE("LANE2006", "Invalid state codes"),
    INVALID_COUNTRY("LANE2007", "Invalid country codes"),
    INVALID_POLYGON("LANE2008", "Invalid polygon coverage"),
    NO_TRANSIT_OPTIONS("LANE2009", "No transit options provided"),
    INVALID_CARRIER("LANE2010", "Invalid carrier code"),
    INVALID_SERVICE_LEVEL("LANE2011", "Invalid service level code"),
    TRANSIT_CODE_EXISTS("LANE2012", "Transit code already exists"),
    INVALID_TRANSIT_DAYS("LANE2013", "Invalid transit days"),
    INVALID_COST("LANE2014", "Invalid cost value"),
    INVALID_PRIORITY("LANE2015", "Invalid priority value"),
    
    // Not Found IDs (3xxx)
    NOT_FOUND("LANE3001", "Lane not found"),
    PIPELINE_NOT_FOUND("LANE3002", "Pipeline configuration not found"),
    
    // Error IDs (4xxx)
    PROCESS_ERROR("LANE4001", "Error processing lane"),
    CREATE_ERROR("LANE4002", "Error creating lane"),
    UPDATE_ERROR("LANE4003", "Error updating lane"),
    DELETE_ERROR("LANE4004", "Error deleting lane"),
    SEARCH_ERROR("LANE4005", "Error searching lanes"),
    INGEST_ERROR("LANE4006", "Error ingesting lane"),
    PERSISTENCE_ERROR("LANE4007", "Error persisting lane"),
    EVENT_ERROR("LANE4008", "Error emitting lane event"),
    
    // Exception IDs (5xxx)
    INTERNAL_ERROR("LANE5001", "Internal server error"),
    DATABASE_ERROR("LANE5002", "Database operation failed"),
    QUEUE_ERROR("LANE5003", "Message queue operation failed");
    
    private final String infoId;
    private final String description;
    
    LaneInfoId(String infoId, String description) {
        this.infoId = infoId;
        this.description = description;
    }
}
