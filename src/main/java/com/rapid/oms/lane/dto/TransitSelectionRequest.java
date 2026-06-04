package com.rapid.oms.lane.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TransitSelectionRequest {
    
    @NotBlank(message = "Facility ID is required")
    private String facilityId;
    
    private String destinationZip;
    
    private String destinationState;
    
    private String destinationCountry;
}
