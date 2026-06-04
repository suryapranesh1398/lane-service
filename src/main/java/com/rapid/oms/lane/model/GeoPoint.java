package com.rapid.oms.lane.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * GeoJSON Point representation for MongoDB geospatial queries
 * Format: { type: "Point", coordinates: [longitude, latitude] }
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GeoPoint {
    
    @Builder.Default
    private String type = "Point";
    
    /**
     * Coordinates as [longitude, latitude]
     */
    private List<Double> coordinates;
    
    public Double getLongitude() {
        return coordinates != null && coordinates.size() >= 2 ? coordinates.get(0) : null;
    }
    
    public Double getLatitude() {
        return coordinates != null && coordinates.size() >= 2 ? coordinates.get(1) : null;
    }
    
    public void setLongitude(Double longitude) {
        if (coordinates == null) {
            coordinates = List.of(longitude, 0.0);
        } else if (coordinates.size() >= 2) {
            coordinates = List.of(longitude, coordinates.get(1));
        }
    }
    
    public void setLatitude(Double latitude) {
        if (coordinates == null) {
            coordinates = List.of(0.0, latitude);
        } else if (coordinates.size() >= 2) {
            coordinates = List.of(coordinates.get(0), latitude);
        }
    }
}
