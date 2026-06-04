package com.rapid.oms.lane.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * GeoJSON Polygon representation for MongoDB geospatial queries
 * Format: { type: "Polygon", coordinates: [[[lng, lat], [lng, lat], ...]] }
 * The outer array contains one or more rings (first is outer boundary, rest are holes)
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GeoPolygon {
    
    @Builder.Default
    private String type = "Polygon";
    
    /**
     * Coordinates as array of rings, where each ring is an array of [longitude, latitude] pairs
     * First ring is the outer boundary, subsequent rings are holes
     */
    private List<List<List<Double>>> coordinates;
}
