package com.rapid.oms.lane.dto;

import com.rapid.oms.lane.model.CoverageType;
import com.rapid.oms.lane.model.GeoPoint;
import com.rapid.oms.lane.model.GeoPolygon;
import com.rapid.oms.lane.model.TransitOption;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Lane Data Transfer Object for API requests/responses
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LaneDTO {
    
    private String laneId;
    
    @NotBlank(message = "Facility ID is required")
    private String facilityId;
    
    @NotBlank(message = "Organization ID is required")
    private String organizationId;
    
    @NotNull(message = "Priority is required")
    @Min(value = 1, message = "Priority must be between 1 and 100")
    @Max(value = 100, message = "Priority must be between 1 and 100")
    private Integer priority;
    
    @Builder.Default
    private Boolean isActive = true;
    
    @NotNull(message = "Coverage type is required")
    private CoverageType coverageType;
    
    // ZIP_RANGE fields
    private String zipRangeStart;
    private String zipRangeEnd;
    private String zipPrefix;
    
    // STATE/COUNTRY fields
    private List<String> state;
    private List<String> country;
    
    // POLYGON fields
    private GeoPolygon coveragePolygon;
    
    // Geospatial
    @Valid
    private GeoPoint location;
    
    private Double maxDistanceMiles;
    
    // Transit options
    @Valid
    private List<TransitOption> transitOptions;
    
    private LocalDateTime lastUpdated;
    private LocalDateTime createdDate;
}
