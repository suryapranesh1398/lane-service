package com.rapid.oms.lane.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rapid.oms.lane.constants.LaneConstants;
import com.rapid.oms.lane.dto.LaneDTO;
import com.rapid.oms.lane.model.*;
import com.rapid.oms.lane.repository.LaneRepository;
import com.rapid.oms.pipeline.engine.MetadataValidator;
import com.rapid.oms.pipeline.engine.ValidationResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.*;

/**
 * Lane Validation Service extending MetaDataValidationService pattern.
 * 
 * Provides:
 * - Schema-driven validation via MetadataValidator
 * - Business-specific validations for Lane entity
 * - Support for partial validation on updates (only changed fields)
 * - Defaulting of optional values per business rules
 * 
 * BUSINESS VALIDATIONS:
 * - Validate if the organizationId exists and active
 * - Validate if the facilityId exists and active
 * - Validate if the CoverageType is present (ZIP_RANGE, STATE, POLYGON, COUNTRY)
 * - Validate coverage fields based on coverageType
 * - Validate location (optional, defaults to facility coordinates)
 * - Validate transit options (at least one required)
 * - Validate carrier codes against active framework configuration
 * - Validate service level codes against active framework configuration
 * - Validate transit codes are unique across all TransitOptions
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class LaneValidationService {
    
    private final MetadataValidator metadataValidator;
    private final ObjectMapper objectMapper;
    private final LaneRepository laneRepository;
    private final RestTemplate restTemplate;
    private final CarrierServiceLevelConfigService configService;
    
    @Value("${service.organization.url:http://localhost:8080/api/v1/organizations}")
    private String organizationServiceUrl;
    
    @Value("${service.facility.url:http://localhost:8081/api/v1/facilities}")
    private String facilityServiceUrl;
    
    @Value("${service.postal-code.url:http://localhost:8084/api/v1/postal-codes}")
    private String postalCodeServiceUrl;
    
    @Value("${validation.graceful:true}")
    private boolean gracefulValidation;
    
    // Valid state codes (TODO: Replace with actual reference service call)
    private static final Set<String> VALID_STATE_CODES = Set.of(
        "AL", "AK", "AZ", "AR", "CA", "CO", "CT", "DE", "FL", "GA",
        "HI", "ID", "IL", "IN", "IA", "KS", "KY", "LA", "ME", "MD",
        "MA", "MI", "MN", "MS", "MO", "MT", "NE", "NV", "NH", "NJ",
        "NM", "NY", "NC", "ND", "OH", "OK", "OR", "PA", "RI", "SC",
        "SD", "TN", "TX", "UT", "VT", "VA", "WA", "WV", "WI", "WY",
        "DC", "PR", "VI", "GU", "AS", "MP"
    );
    
    // Valid country codes (TODO: Replace with actual reference service call)
    private static final Set<String> VALID_COUNTRY_CODES = Set.of(
        "US", "CA", "MX", "GB", "DE", "FR", "ES", "IT", "JP", "CN",
        "AU", "NZ", "BR", "AR", "CL", "CO", "PE", "IN", "KR", "SG",
        "HK", "TW", "PH", "MY", "TH", "VN", "ID", "ZA", "AE", "SA"
    );
    
    /**
     * Apply default values to LaneDTO
     */
    public void applyDefaults(LaneDTO laneDTO) {
        if (laneDTO.getIsActive() == null) {
            laneDTO.setIsActive(true);
        }
    }
    
    /**
     * Perform full validation on a lane (for creates)
     * 
     * @param laneDTO The lane to validate
     * @return Map of field to error message (empty if valid)
     */
    public Map<String, String> validateFull(LaneDTO laneDTO) {
        log.info("Performing full validation for lane: facilityId={}, priority={}", 
            laneDTO.getFacilityId(), laneDTO.getPriority());
        
        Map<String, String> errors = new LinkedHashMap<>();
        
        // 1. Schema-driven validation via MetadataValidator
        Map<String, Object> payload = objectMapper.convertValue(
            laneDTO, new TypeReference<Map<String, Object>>() {});
        
        ValidationResult schemaValidation = metadataValidator.validate(LaneConstants.ENTITY_TYPE, payload);
        if (!schemaValidation.isValid()) {
            schemaValidation.getErrors().forEach(err -> errors.put(err.getField(), err.getMessage()));
        }
        
        // 2. Business-specific validations
        errors.putAll(validateBusinessRules(laneDTO, true));
        
        log.info("Full validation for lane completed with {} errors", errors.size());
        
        return errors;
    }
    
    /**
     * Perform partial validation on a lane (for updates - only changed fields)
     * 
     * @param laneDTO The updated lane DTO
     * @param existingLane The existing lane from database
     * @return Map of field to error message (empty if valid)
     */
    public Map<String, String> validatePartial(LaneDTO laneDTO, Lane existingLane) {
        log.info("Performing partial validation for lane: {}", laneDTO.getLaneId());
        
        Map<String, String> errors = new LinkedHashMap<>();
        
        // Identify changed fields and validate only those
        Map<String, Object> changedFields = identifyChangedFields(laneDTO, existingLane);
        
        if (changedFields.isEmpty()) {
            log.info("No fields changed for lane: {}", laneDTO.getLaneId());
            return errors;
        }
        
        log.debug("Changed fields for lane {}: {}", laneDTO.getLaneId(), changedFields.keySet());
        
        // Validate changed fields via schema (partial mode — skips required checks for absent fields)
        ValidationResult schemaValidation = metadataValidator.validatePartial(LaneConstants.ENTITY_TYPE, changedFields);
        if (!schemaValidation.isValid()) {
            schemaValidation.getErrors().forEach(err -> errors.put(err.getField(), err.getMessage()));
        }
        
        // Re-validate business rules that might be affected by changed fields
        errors.putAll(validateAffectedBusinessRules(laneDTO, changedFields));
        
        log.info("Partial validation for lane completed with {} errors", errors.size());
        
        return errors;
    }
    
    /**
     * Identify fields that have changed between DTO and existing entity
     */
    private Map<String, Object> identifyChangedFields(LaneDTO dto, Lane existing) {
        Map<String, Object> changedFields = new LinkedHashMap<>();
        
        if (dto.getFacilityId() != null && !dto.getFacilityId().equals(existing.getFacilityId())) {
            changedFields.put("facilityId", dto.getFacilityId());
        }
        if (dto.getOrganizationId() != null && !dto.getOrganizationId().equals(existing.getOrganizationId())) {
            changedFields.put("organizationId", dto.getOrganizationId());
        }
        if (dto.getPriority() != null && !dto.getPriority().equals(existing.getPriority())) {
            changedFields.put("priority", dto.getPriority());
        }
        if (dto.getCoverageType() != null && !dto.getCoverageType().equals(existing.getCoverageType())) {
            changedFields.put("coverageType", dto.getCoverageType());
        }
        if (dto.getZipRangeStart() != null && !dto.getZipRangeStart().equals(existing.getZipRangeStart())) {
            changedFields.put("zipRangeStart", dto.getZipRangeStart());
        }
        if (dto.getZipRangeEnd() != null && !dto.getZipRangeEnd().equals(existing.getZipRangeEnd())) {
            changedFields.put("zipRangeEnd", dto.getZipRangeEnd());
        }
        if (dto.getZipPrefix() != null && !dto.getZipPrefix().equals(existing.getZipPrefix())) {
            changedFields.put("zipPrefix", dto.getZipPrefix());
        }
        if (dto.getState() != null && !dto.getState().equals(existing.getState())) {
            changedFields.put("state", dto.getState());
        }
        if (dto.getCountry() != null && !dto.getCountry().equals(existing.getCountry())) {
            changedFields.put("country", dto.getCountry());
        }
        if (dto.getCoveragePolygon() != null && !dto.getCoveragePolygon().equals(existing.getCoveragePolygon())) {
            changedFields.put("coveragePolygon", dto.getCoveragePolygon());
        }
        if (dto.getLocation() != null && !dto.getLocation().equals(existing.getLocation())) {
            changedFields.put("location", dto.getLocation());
        }
        if (dto.getMaxDistanceMiles() != null && !dto.getMaxDistanceMiles().equals(existing.getMaxDistanceMiles())) {
            changedFields.put("maxDistanceMiles", dto.getMaxDistanceMiles());
        }
        if (dto.getTransitOptions() != null && !dto.getTransitOptions().equals(existing.getTransitOptions())) {
            changedFields.put("transitOptions", dto.getTransitOptions());
        }
        
        return changedFields;
    }
    
    /**
     * Validate all business rules
     */
    private Map<String, String> validateBusinessRules(LaneDTO laneDTO, boolean isFullValidation) {
        Map<String, String> errors = new LinkedHashMap<>();
        
        // 1. Validate organization exists and is active
        errors.putAll(validateOrganization(laneDTO.getOrganizationId()));
        
        // 2. Validate facility exists and is active
        errors.putAll(validateFacility(laneDTO.getFacilityId(), laneDTO.getOrganizationId()));
        
        // 3. Validate coverage type
        errors.putAll(validateCoverageType(laneDTO));
        
        // 4. Validate coverage fields based on type
        errors.putAll(validateCoverageFields(laneDTO));
        
        // 5. Validate location
        errors.putAll(validateLocation(laneDTO));
        
        // 6. Validate transit options
        errors.putAll(validateTransitOptions(laneDTO.getTransitOptions(), laneDTO.getLaneId()));
        
        return errors;
    }
    
    /**
     * Validate only business rules affected by changed fields
     */
    private Map<String, String> validateAffectedBusinessRules(LaneDTO laneDTO, Map<String, Object> changedFields) {
        Map<String, String> errors = new LinkedHashMap<>();
        
        if (changedFields.containsKey("organizationId")) {
            errors.putAll(validateOrganization(laneDTO.getOrganizationId()));
        }
        
        if (changedFields.containsKey("facilityId")) {
            errors.putAll(validateFacility(laneDTO.getFacilityId(), laneDTO.getOrganizationId()));
        }
        
        if (changedFields.containsKey("coverageType") || changedFields.containsKey("zipRangeStart") ||
            changedFields.containsKey("zipRangeEnd") || changedFields.containsKey("zipPrefix") ||
            changedFields.containsKey("state") || changedFields.containsKey("country") ||
            changedFields.containsKey("coveragePolygon")) {
            errors.putAll(validateCoverageType(laneDTO));
            errors.putAll(validateCoverageFields(laneDTO));
        }
        
        if (changedFields.containsKey("location")) {
            errors.putAll(validateLocation(laneDTO));
        }
        
        if (changedFields.containsKey("transitOptions")) {
            errors.putAll(validateTransitOptions(laneDTO.getTransitOptions(), laneDTO.getLaneId()));
        }
        
        return errors;
    }
    
    // ========== Individual Validation Methods ==========
    
    /**
     * Validate organization exists and is active
     */
    private Map<String, String> validateOrganization(String organizationId) {
        Map<String, String> errors = new LinkedHashMap<>();
        
        if (organizationId == null || organizationId.isBlank()) {
            errors.put("organizationId", "Organization ID is required");
            return errors;
        }
        
        if (!gracefulValidation) {
            try {
                String url = organizationServiceUrl + "/" + organizationId;
                ResponseEntity<Map<String, Object>> response = restTemplate.exchange(url, HttpMethod.GET, null,
                        new ParameterizedTypeReference<Map<String, Object>>() {});
                
                if (response.getStatusCode() == HttpStatus.OK && response.getBody() != null) {
                    Boolean isActive = (Boolean) response.getBody().get("isActive");
                    if (isActive != null && !isActive) {
                        errors.put("organizationId", LaneConstants.ERR_ORGANIZATION_NOT_FOUND);
                    }
                }
            } catch (HttpClientErrorException.NotFound e) {
                errors.put("organizationId", LaneConstants.ERR_ORGANIZATION_NOT_FOUND);
            } catch (Exception e) {
                log.warn("Organization validation service unavailable: {}", e.getMessage());
                // Graceful handling - don't fail if service is unavailable
            }
        } else {
            log.debug("Graceful validation enabled - skipping organization service call for {}", organizationId);
        }
        
        return errors;
    }
    
    /**
     * Validate facility exists and is active
     */
    private Map<String, String> validateFacility(String facilityId, String organizationId) {
        Map<String, String> errors = new LinkedHashMap<>();
        
        if (facilityId == null || facilityId.isBlank()) {
            errors.put("facilityId", "Facility ID is required");
            return errors;
        }
        
        if (!gracefulValidation) {
            try {
                String url = facilityServiceUrl + "/" + facilityId;
                ResponseEntity<Map<String, Object>> response = restTemplate.exchange(url, HttpMethod.GET, null,
                        new ParameterizedTypeReference<Map<String, Object>>() {},
                        Map.of("organizationId", organizationId != null ? organizationId : ""));
                
                if (response.getStatusCode() == HttpStatus.OK && response.getBody() != null) {
                    Boolean isActive = (Boolean) response.getBody().get("isActive");
                    if (isActive != null && !isActive) {
                        errors.put("facilityId", LaneConstants.ERR_FACILITY_NOT_FOUND);
                    }
                }
            } catch (HttpClientErrorException.NotFound e) {
                errors.put("facilityId", LaneConstants.ERR_FACILITY_NOT_FOUND);
            } catch (Exception e) {
                log.warn("Facility validation service unavailable: {}", e.getMessage());
                // Graceful handling - don't fail if service is unavailable
            }
        } else {
            log.debug("Graceful validation enabled - skipping facility service call for {}", facilityId);
        }
        
        return errors;
    }
    
    /**
     * Validate coverage type is present and valid
     */
    private Map<String, String> validateCoverageType(LaneDTO laneDTO) {
        Map<String, String> errors = new LinkedHashMap<>();
        
        if (laneDTO.getCoverageType() == null) {
            errors.put("coverageType", "Coverage type is required");
            return errors;
        }
        
        // The CoverageType enum itself validates the allowed values
        try {
            CoverageType.valueOf(laneDTO.getCoverageType().name());
        } catch (IllegalArgumentException e) {
            errors.put("coverageType", LaneConstants.ERR_INVALID_COVERAGE_TYPE);
        }
        
        return errors;
    }
    
    /**
     * Validate coverage fields based on coverage type
     */
    private Map<String, String> validateCoverageFields(LaneDTO laneDTO) {
        Map<String, String> errors = new LinkedHashMap<>();
        
        if (laneDTO.getCoverageType() == null) {
            return errors;
        }
        
        switch (laneDTO.getCoverageType()) {
            case ZIP_RANGE:
                errors.putAll(validateZipRangeCoverage(laneDTO));
                break;
            case STATE:
                errors.putAll(validateStateCoverage(laneDTO));
                break;
            case COUNTRY:
                errors.putAll(validateCountryCoverage(laneDTO));
                break;
            case POLYGON:
                errors.putAll(validatePolygonCoverage(laneDTO));
                break;
        }
        
        return errors;
    }
    
    /**
     * Validate ZIP_RANGE coverage
     * Either (zipRangeStart and zipRangeEnd) or (zipPrefix) must be present
     */
    private Map<String, String> validateZipRangeCoverage(LaneDTO laneDTO) {
        Map<String, String> errors = new LinkedHashMap<>();
        
        boolean hasRange = laneDTO.getZipRangeStart() != null && laneDTO.getZipRangeEnd() != null;
        boolean hasPrefix = laneDTO.getZipPrefix() != null && !laneDTO.getZipPrefix().isBlank();
        
        if (!hasRange && !hasPrefix) {
            errors.put("coverage", LaneConstants.ERR_INVALID_ZIP_RANGE);
            return errors;
        }
        
        // Validate zip range
        if (hasRange) {
            if (laneDTO.getZipRangeStart().compareTo(laneDTO.getZipRangeEnd()) > 0) {
                errors.put("zipRangeStart", "ZIP range start must be less than or equal to end");
            }
            
            // Validate against postal code collection (if not graceful)
            if (!gracefulValidation) {
                errors.putAll(validateZipCodesExist(laneDTO.getZipRangeStart(), laneDTO.getZipRangeEnd()));
            }
        }
        
        // Validate zip prefix
        if (hasPrefix) {
            if (laneDTO.getZipPrefix().length() > 5) {
                errors.put("zipPrefix", "ZIP prefix must be at most 5 characters");
            }
            
            // Validate against postal code collection (if not graceful)
            if (!gracefulValidation) {
                errors.putAll(validateZipPrefixExists(laneDTO.getZipPrefix()));
            }
        }
        
        return errors;
    }
    
    /**
     * Validate zip codes exist in postal code collection
     */
    private Map<String, String> validateZipCodesExist(String zipStart, String zipEnd) {
        Map<String, String> errors = new LinkedHashMap<>();
        
        try {
            String url = postalCodeServiceUrl + "/validate/range?start=" + zipStart + "&end=" + zipEnd;
            ResponseEntity<Map<String, Object>> response = restTemplate.exchange(url, HttpMethod.GET, null,
                    new ParameterizedTypeReference<Map<String, Object>>() {});
            
            if (response.getStatusCode() == HttpStatus.OK && response.getBody() != null) {
                Boolean valid = (Boolean) response.getBody().get("valid");
                if (valid != null && !valid) {
                    errors.put("zipRange", "ZIP range contains no valid postal codes");
                }
            }
        } catch (Exception e) {
            log.warn("Postal code validation service unavailable: {}", e.getMessage());
            // Graceful handling - don't fail if service is unavailable
        }
        
        return errors;
    }
    
    /**
     * Validate zip prefix exists in postal code collection
     */
    private Map<String, String> validateZipPrefixExists(String prefix) {
        Map<String, String> errors = new LinkedHashMap<>();
        
        try {
            String url = postalCodeServiceUrl + "/validate/prefix?prefix=" + prefix;
            ResponseEntity<Map<String, Object>> response = restTemplate.exchange(url, HttpMethod.GET, null,
                    new ParameterizedTypeReference<Map<String, Object>>() {});
            
            if (response.getStatusCode() == HttpStatus.OK && response.getBody() != null) {
                Boolean valid = (Boolean) response.getBody().get("valid");
                if (valid != null && !valid) {
                    errors.put("zipPrefix", "ZIP prefix does not match any valid postal codes");
                }
            }
        } catch (Exception e) {
            log.warn("Postal code validation service unavailable: {}", e.getMessage());
            // Graceful handling - don't fail if service is unavailable
        }
        
        return errors;
    }
    
    /**
     * Validate STATE coverage
     */
    private Map<String, String> validateStateCoverage(LaneDTO laneDTO) {
        Map<String, String> errors = new LinkedHashMap<>();
        
        if (laneDTO.getState() == null || laneDTO.getState().isEmpty()) {
            errors.put("state", LaneConstants.ERR_INVALID_STATE_COVERAGE);
            return errors;
        }
        
        // Validate each state code
        if (!gracefulValidation) {
            // Use postal code service for validation
            errors.putAll(validateStateCodesWithService(laneDTO.getState()));
        } else {
            // Fallback to hardcoded validation
            for (String stateCode : laneDTO.getState()) {
                if (!VALID_STATE_CODES.contains(stateCode.toUpperCase())) {
                    errors.put("state", "Invalid state code: " + stateCode + 
                        ". Must be valid two-letter US state code.");
                }
            }
        }
        
        return errors;
    }
    
    /**
     * Validate state codes against postal code service
     */
    private Map<String, String> validateStateCodesWithService(List<String> stateCodes) {
        Map<String, String> errors = new LinkedHashMap<>();
        
        try {
            String url = postalCodeServiceUrl + "/validate/states";
            ResponseEntity<Map<String, Object>> response = restTemplate.exchange(url, HttpMethod.POST,
                    new HttpEntity<>(stateCodes), new ParameterizedTypeReference<Map<String, Object>>() {});
            
            if (response.getStatusCode() == HttpStatus.OK && response.getBody() != null) {
                Boolean valid = (Boolean) response.getBody().get("valid");
                if (valid != null && !valid) {
                    @SuppressWarnings("unchecked")
                    List<String> invalidCodes = (List<String>) response.getBody().get("invalidCodes");
                    if (invalidCodes != null && !invalidCodes.isEmpty()) {
                        errors.put("state", "Invalid state codes: " + String.join(", ", invalidCodes));
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Postal code service unavailable for state validation, using fallback: {}", e.getMessage());
            // Fallback to hardcoded validation
            for (String stateCode : stateCodes) {
                if (!VALID_STATE_CODES.contains(stateCode.toUpperCase())) {
                    errors.put("state", "Invalid state code: " + stateCode);
                }
            }
        }
        
        return errors;
    }
    
    /**
     * Validate COUNTRY coverage
     */
    private Map<String, String> validateCountryCoverage(LaneDTO laneDTO) {
        Map<String, String> errors = new LinkedHashMap<>();
        
        if (laneDTO.getCountry() == null || laneDTO.getCountry().isEmpty()) {
            errors.put("country", LaneConstants.ERR_INVALID_COUNTRY_COVERAGE);
            return errors;
        }
        
        // Validate each country code
        if (!gracefulValidation) {
            // Use postal code service for validation
            errors.putAll(validateCountryCodesWithService(laneDTO.getCountry()));
        } else {
            // Fallback to hardcoded validation
            for (String countryCode : laneDTO.getCountry()) {
                if (!VALID_COUNTRY_CODES.contains(countryCode.toUpperCase())) {
                    errors.put("country", "Invalid country code: " + countryCode + 
                        ". Must be valid ISO 3166-1 alpha-2 country code.");
                }
            }
        }
        
        return errors;
    }
    
    /**
     * Validate country codes against postal code service
     */
    private Map<String, String> validateCountryCodesWithService(List<String> countryCodes) {
        Map<String, String> errors = new LinkedHashMap<>();
        
        try {
            String url = postalCodeServiceUrl + "/validate/countries";
            ResponseEntity<Map<String, Object>> response = restTemplate.exchange(url, HttpMethod.POST,
                    new HttpEntity<>(countryCodes), new ParameterizedTypeReference<Map<String, Object>>() {});
            
            if (response.getStatusCode() == HttpStatus.OK && response.getBody() != null) {
                Boolean valid = (Boolean) response.getBody().get("valid");
                if (valid != null && !valid) {
                    @SuppressWarnings("unchecked")
                    List<String> invalidCodes = (List<String>) response.getBody().get("invalidCodes");
                    if (invalidCodes != null && !invalidCodes.isEmpty()) {
                        errors.put("country", "Invalid country codes: " + String.join(", ", invalidCodes));
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Postal code service unavailable for country validation, using fallback: {}", e.getMessage());
            // Fallback to hardcoded validation
            for (String countryCode : countryCodes) {
                if (!VALID_COUNTRY_CODES.contains(countryCode.toUpperCase())) {
                    errors.put("country", "Invalid country code: " + countryCode);
                }
            }
        }
        
        return errors;
    }
    
    /**
     * Validate POLYGON coverage
     */
    private Map<String, String> validatePolygonCoverage(LaneDTO laneDTO) {
        Map<String, String> errors = new LinkedHashMap<>();
        
        if (laneDTO.getCoveragePolygon() == null) {
            errors.put("coveragePolygon", LaneConstants.ERR_INVALID_POLYGON);
            return errors;
        }
        
        GeoPolygon polygon = laneDTO.getCoveragePolygon();
        
        if (!"Polygon".equals(polygon.getType())) {
            errors.put("coveragePolygon.type", "Polygon type must be 'Polygon'");
        }
        
        if (polygon.getCoordinates() == null || polygon.getCoordinates().isEmpty()) {
            errors.put("coveragePolygon.coordinates", "Polygon coordinates are required");
        } else {
            // GeoJSON Polygon: coordinates is array of rings, first ring is exterior boundary
            List<List<List<Double>>> rings = polygon.getCoordinates();
            
            // Validate each ring
            for (int ringIdx = 0; ringIdx < rings.size(); ringIdx++) {
                List<List<Double>> ring = rings.get(ringIdx);
                String ringName = ringIdx == 0 ? "exterior boundary" : "hole " + ringIdx;
                
                if (ring.size() < 4) {
                    errors.put("coveragePolygon.coordinates[" + ringIdx + "]", 
                        "Polygon " + ringName + " must have at least 4 coordinate pairs");
                    continue;
                }
                
                // Validate polygon ring is closed (first point equals last point)
                List<Double> first = ring.get(0);
                List<Double> last = ring.get(ring.size() - 1);
                if (!first.equals(last)) {
                    errors.put("coveragePolygon.coordinates[" + ringIdx + "]", 
                        "Polygon " + ringName + " must be closed (first and last coordinates must match)");
                }
                
                // Validate each coordinate pair in the ring
                for (int i = 0; i < ring.size(); i++) {
                    List<Double> coord = ring.get(i);
                    if (coord.size() != 2) {
                        errors.put("coveragePolygon.coordinates[" + ringIdx + "][" + i + "]", 
                            "Each coordinate must have exactly 2 values [longitude, latitude]");
                    }
                }
            }
        }
        
        return errors;
    }
    
    /**
     * Validate location (optional, defaults to facility coordinates if not present)
     */
    private Map<String, String> validateLocation(LaneDTO laneDTO) {
        Map<String, String> errors = new LinkedHashMap<>();
        
        // Location is not mandatory
        if (laneDTO.getLocation() == null) {
            // If not present, should default to facility coordinates
            // This will be handled in the process component
            log.debug("Location not provided, will default to facility coordinates");
            return errors;
        }
        
        GeoPoint location = laneDTO.getLocation();
        
        // Validate coordinates are within valid ranges
        if (location.getCoordinates() != null) {
            if (location.getCoordinates().size() != 2) {
                errors.put("location.coordinates", "Location must have exactly 2 coordinates [longitude, latitude]");
            } else {
                Double longitude = location.getCoordinates().get(0);
                Double latitude = location.getCoordinates().get(1);
                
                if (longitude < -180 || longitude > 180) {
                    errors.put("location.coordinates[0]", "Longitude must be between -180 and 180");
                }
                if (latitude < -90 || latitude > 90) {
                    errors.put("location.coordinates[1]", "Latitude must be between -90 and 90");
                }
                
                // Validate against facility location if not in graceful mode
                if (!gracefulValidation && errors.isEmpty()) {
                    errors.putAll(validateLocationAgainstFacility(
                        laneDTO.getFacilityId(), 
                        laneDTO.getOrganizationId(),
                        longitude, 
                        latitude
                    ));
                }
            }
        }
        
        return errors;
    }
    
    /**
     * Validate that location coordinates are reasonable for the facility
     * Uses facility service to get facility's zip code, then postal code service for coordinates
     */
    private Map<String, String> validateLocationAgainstFacility(
            String facilityId, String organizationId, Double longitude, Double latitude) {
        Map<String, String> errors = new LinkedHashMap<>();
        
        try {
            // Get facility details
            String facilityUrl = facilityServiceUrl + "/" + facilityId;
            ResponseEntity<Map<String, Object>> facilityResponse = restTemplate.exchange(facilityUrl, HttpMethod.GET, null,
                    new ParameterizedTypeReference<Map<String, Object>>() {});
            
            if (facilityResponse.getStatusCode() != HttpStatus.OK || facilityResponse.getBody() == null) {
                log.debug("Could not fetch facility for location validation");
                return errors;
            }
            
            // Extract facility's zip code from address
            @SuppressWarnings("unchecked")
            Map<String, Object> data = (Map<String, Object>) facilityResponse.getBody().get("data");
            if (data == null) {
                data = facilityResponse.getBody();
            }
            
            @SuppressWarnings("unchecked")
            Map<String, Object> address = (Map<String, Object>) data.get("address");
            if (address == null) {
                log.debug("Facility has no address, skipping location validation");
                return errors;
            }
            
            String facilityZipCode = (String) address.get("zipCode");
            if (facilityZipCode == null || facilityZipCode.isBlank()) {
                log.debug("Facility has no zip code, skipping location validation");
                return errors;
            }
            
            // Get coordinates for facility's zip code
            String coordUrl = postalCodeServiceUrl + "/zip/" + facilityZipCode + "/coordinates";
            ResponseEntity<Map<String, Object>> coordResponse = restTemplate.exchange(coordUrl, HttpMethod.GET, null,
                    new ParameterizedTypeReference<Map<String, Object>>() {});
            
            if (coordResponse.getStatusCode() != HttpStatus.OK || coordResponse.getBody() == null) {
                log.debug("Could not fetch coordinates for facility zip code: {}", facilityZipCode);
                return errors;
            }
            
            Double facilityLng = ((Number) coordResponse.getBody().get("longitude")).doubleValue();
            Double facilityLat = ((Number) coordResponse.getBody().get("latitude")).doubleValue();
            
            // Calculate distance between provided location and facility location
            double distanceMiles = calculateDistanceMiles(latitude, longitude, facilityLat, facilityLng);
            
            // Warn if distance is greater than a reasonable threshold (e.g., 100 miles)
            double maxReasonableDistance = 100.0;
            if (distanceMiles > maxReasonableDistance) {
                log.warn("Lane location ({}, {}) is {} miles from facility {} location ({}, {})",
                    latitude, longitude, String.format("%.2f", distanceMiles), 
                    facilityId, facilityLat, facilityLng);
                errors.put("location", String.format(
                    "Location is %.1f miles from facility. Consider using facility coordinates instead.", 
                    distanceMiles));
            }
            
        } catch (Exception e) {
            log.debug("Could not validate location against facility: {}", e.getMessage());
            // Graceful handling - don't fail if services are unavailable
        }
        
        return errors;
    }
    
    /**
     * Calculate distance between two coordinates in miles using Haversine formula
     */
    private double calculateDistanceMiles(double lat1, double lon1, double lat2, double lon2) {
        final double R = 3958.8; // Earth's radius in miles
        
        double lat1Rad = Math.toRadians(lat1);
        double lat2Rad = Math.toRadians(lat2);
        double deltaLat = Math.toRadians(lat2 - lat1);
        double deltaLon = Math.toRadians(lon2 - lon1);
        
        double a = Math.sin(deltaLat / 2) * Math.sin(deltaLat / 2) +
                   Math.cos(lat1Rad) * Math.cos(lat2Rad) *
                   Math.sin(deltaLon / 2) * Math.sin(deltaLon / 2);
        
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        
        return R * c;
    }
    
    /**
     * Validate transit options
     */
    private Map<String, String> validateTransitOptions(List<TransitOption> transitOptions, String currentLaneId) {
        Map<String, String> errors = new LinkedHashMap<>();
        
        if (transitOptions == null || transitOptions.isEmpty()) {
            errors.put("transitOptions", LaneConstants.ERR_TRANSIT_OPTIONS_REQUIRED);
            return errors;
        }
        
        Set<String> transitCodes = new HashSet<>();
        Set<Integer> ranks = new HashSet<>();
        
        for (int i = 0; i < transitOptions.size(); i++) {
            TransitOption option = transitOptions.get(i);
            String prefix = "transitOptions[" + i + "]";
            
            // Validate rank (mandatory)
            if (option.getRank() == null) {
                errors.put(prefix + ".rank", "Rank is required");
            } else {
                if (ranks.contains(option.getRank())) {
                    errors.put(prefix + ".rank", "Duplicate rank: " + option.getRank());
                }
                ranks.add(option.getRank());
            }
            
            // Validate carrier (mandatory) - must be from active framework configuration
            if (option.getCarrier() == null || option.getCarrier().isBlank()) {
                errors.put(prefix + ".carrier", "Carrier is required");
            } else if (!configService.isValidCarrier(option.getCarrier())) {
                errors.put(prefix + ".carrier", LaneConstants.ERR_INVALID_CARRIER + 
                    ". Valid values: " + getValidCarrierCodes());
            }
            
            // Validate service level (mandatory) - must be from active framework configuration
            if (option.getServiceLevel() == null || option.getServiceLevel().isBlank()) {
                errors.put(prefix + ".serviceLevel", "Service level is required");
            } else if (!configService.isValidServiceLevel(option.getServiceLevel())) {
                errors.put(prefix + ".serviceLevel", LaneConstants.ERR_INVALID_SERVICE_LEVEL + 
                    ". Valid values: " + getValidServiceLevelCodes());
            }
            
            // Validate transit code (mandatory, unique across all TransitOptions in system)
            if (option.getTransitCode() == null || option.getTransitCode().isBlank()) {
                errors.put(prefix + ".transitCode", "Transit code is required");
            } else {
                if (option.getTransitCode().length() != 4) {
                    errors.put(prefix + ".transitCode", "Transit code must be exactly 4 characters");
                }
                
                // Check uniqueness within request
                if (transitCodes.contains(option.getTransitCode().toUpperCase())) {
                    errors.put(prefix + ".transitCode", "Duplicate transit code in request: " + option.getTransitCode());
                }
                transitCodes.add(option.getTransitCode().toUpperCase());
                
                // Check uniqueness across all lanes in system
                if (isTransitCodeExists(option.getTransitCode(), currentLaneId)) {
                    errors.put(prefix + ".transitCode", LaneConstants.ERR_TRANSIT_CODE_EXISTS + 
                        ": " + option.getTransitCode());
                }
            }
            
            // Validate transit days (mandatory; SAME day = 0, all other service levels >= 1)
            if (option.getTransitDays() == null) {
                errors.put(prefix + ".transitDays", "Transit days is required");
            } else if ("SAME".equalsIgnoreCase(option.getServiceLevel())) {
                if (option.getTransitDays() != 0) {
                    errors.put(prefix + ".transitDays", "Transit days must be 0 for SAME day service level");
                }
            } else if (option.getTransitDays() < 1) {
                errors.put(prefix + ".transitDays", "Transit days must be at least 1");
            }
            
            // Validate cost (mandatory, min value 1)
            if (option.getCost() == null) {
                errors.put(prefix + ".cost", "Cost is required");
            } else if (option.getCost() < 1) {
                errors.put(prefix + ".cost", "Cost must be at least 1");
            }
            
            // Validate optional cost modifiers (if present, must be > 0)
            if (option.getCostPerMile() != null && option.getCostPerMile() <= 0) {
                errors.put(prefix + ".costPerMile", "Cost per mile must be greater than 0");
            }
            
            if (option.getCostPerPound() != null && option.getCostPerPound() <= 0) {
                errors.put(prefix + ".costPerPound", "Cost per pound must be greater than 0");
            }
        }
        
        return errors;
    }
    
    /**
     * Check if transit code exists in any lane
     */
    private boolean isTransitCodeExists(String transitCode, String excludeLaneId) {
        List<Lane> allLanes = laneRepository.findAll();
        
        for (Lane lane : allLanes) {
            // Exclude current lane from check (for updates)
            if (excludeLaneId != null && excludeLaneId.equals(lane.getLaneId())) {
                continue;
            }
            
            if (lane.getTransitOptions() != null) {
                for (TransitOption option : lane.getTransitOptions()) {
                    if (option.getTransitCode() != null && 
                        option.getTransitCode().equalsIgnoreCase(transitCode)) {
                        return true;
                    }
                }
            }
        }
        
        return false;
    }
    
    /**
     * Get valid carrier codes from active framework configuration, as comma-separated string
     */
    private String getValidCarrierCodes() {
        Set<String> codes = new LinkedHashSet<>(configService.getActiveCarrierCodes());
        return String.join(", ", codes);
    }

    /**
     * Get valid service level codes from active framework configuration, as comma-separated string
     */
    private String getValidServiceLevelCodes() {
        Set<String> codes = new LinkedHashSet<>(configService.getActiveServiceLevelCodes());
        return String.join(", ", codes);
    }
}
