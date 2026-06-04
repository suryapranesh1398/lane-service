package com.rapid.oms.lane.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Transit option for a shipping lane
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TransitOption {
    
    @NotNull(message = "Rank is required")
    @Positive(message = "Rank must be positive")
    private Integer rank; // Lower rank = higher preference
    
    @NotBlank(message = "Carrier is required")
    private String carrier; // FEDEX, UPS, USPS, etc. - choose from Carrier ENUM
    
    @NotBlank(message = "Service level is required")
    private String serviceLevel; // GRND, 1DAY, 2DAY, 3DAY, NDAY - choose from ServiceLevel ENUM
    
    @NotBlank(message = "Transit code is required")
    @Size(min = 4, max = 4, message = "Transit code must be exactly 4 characters")
    private String transitCode; // Unique four letter identifier across all TransitOptions
    
    @NotNull(message = "Transit days is required")
    @Min(value = 1, message = "Transit days must be at least 1")
    private Integer transitDays;
    
    @NotNull(message = "Cost is required")
    @Min(value = 1, message = "Cost must be at least 1")
    private Double cost;
    
    @Builder.Default
    private Boolean isActive = true;
    
    // Optional cost modifiers - if present, must be > 0
    @Positive(message = "Cost per mile must be positive if provided")
    private Double costPerMile;
    
    @Positive(message = "Cost per pound must be positive if provided")
    private Double costPerPound;
}
