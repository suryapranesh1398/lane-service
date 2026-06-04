package com.rapid.oms.lane.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.GeoSpatialIndexType;
import org.springframework.data.mongodb.core.index.GeoSpatialIndexed;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Lane model for defining shipping routes from a facility to destinations
 * Supports multiple coverage types: ZIP_RANGE, STATE, and POLYGON (geospatial)
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "lanes")
@CompoundIndex(name = "facility_active_priority_idx", def = "{'facilityId': 1, 'isActive': 1, 'priority': 1}")
public class Lane {

    /** MongoDB document identifier (auto-generated ObjectId). */
    @Id
    private String id;

    /** Business-unique lane identifier (e.g. "LN-WH001-ORG001-01"). */
    @Indexed(unique = true)
    private String laneId;

    @NotBlank(message = "Facility ID is required")
    @Indexed
    private String facilityId;

    @Indexed
    private String organizationId;
    
    @NotNull(message = "Priority is required")
    @Min(value = 1, message = "Priority must be between 1 and 100")
    @Max(value = 100, message = "Priority must be between 1 and 100")
    private Integer priority; // 1-100 (lower = higher priority)
    
    @Builder.Default
    private Boolean isActive = true;
    
    // Coverage type determines which fields are used
    @NotNull(message = "Coverage type is required")
    private CoverageType coverageType;
    
    // ===== ZIP_RANGE fields =====
    private String zipRangeStart;
    private String zipRangeEnd;
    private String zipPrefix; // For regex matching: /^900/
    
    // ===== STATE/COUNTRY fields =====
    private List<String> state;
    private List<String> country;
    
    // ===== POLYGON fields =====
    private GeoPolygon coveragePolygon;
    
    // For geospatial queries (facility location)
    @GeoSpatialIndexed(name = "location_2dsphere", type = GeoSpatialIndexType.GEO_2DSPHERE)
    @Valid
    private GeoPoint location;
    
    private Double maxDistanceMiles;
    
    // Embedded transit options
    @Valid
    private List<TransitOption> transitOptions;
    
    private LocalDateTime lastUpdated;
    private LocalDateTime createdDate;
}
