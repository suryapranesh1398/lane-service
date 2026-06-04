package com.rapid.oms.lane.service;

import com.rapid.oms.lane.dto.LaneDTO;
import com.rapid.oms.lane.model.*;
import com.rapid.oms.lane.repository.LaneRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class LaneService {
    
    private final LaneRepository laneRepository;
    
    // ========== Controller Support Methods ==========
    
    /**
     * Check if lane exists by composite key (facilityId + priority + organizationId)
     */
    public boolean existsByFacilityIdPriorityAndOrg(String facilityId, Integer priority, String organizationId) {
        return laneRepository.existsByFacilityIdAndPriorityAndOrganizationId(facilityId, priority, organizationId);
    }
    
    /**
     * Find lane by composite key (facilityId + priority + organizationId)
     */
    public Optional<Lane> findByFacilityIdPriorityAndOrg(String facilityId, Integer priority, String organizationId) {
        return laneRepository.findByFacilityIdAndPriorityAndOrganizationId(facilityId, priority, organizationId);
    }
    
    /**
     * Find lane by laneId and organizationId
     */
    public Optional<Lane> findByLaneIdAndOrg(String laneId, String organizationId) {
        return laneRepository.findByLaneIdAndOrganizationId(laneId, organizationId);
    }
    
    /**
     * Get lane by ID and organization, converting to DTO
     * @throws IllegalArgumentException if lane not found
     */
    public LaneDTO getLaneByIdAndOrg(String laneId, String organizationId) {
        Lane lane = laneRepository.findByLaneIdAndOrganizationId(laneId, organizationId)
            .orElseThrow(() -> new IllegalArgumentException("Lane not found: " + laneId));
        return convertToDTO(lane);
    }
    
    /**
     * Get lanes by facility ID and organization ID
     */
    public List<LaneDTO> getLanesByFacilityAndOrg(String facilityId, String organizationId) {
        List<Lane> lanes = laneRepository.findByFacilityIdAndOrganizationId(facilityId, organizationId);
        return lanes.stream()
            .map(this::convertToDTO)
            .collect(Collectors.toList());
    }
    
    /**
     * Get all active lanes for an organization with pagination
     */
    public Page<LaneDTO> getLanesByOrganisationPaged(String organizationId, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "lastUpdated"));
        Page<Lane> lanePage = laneRepository.findByOrganizationIdAndIsActiveOrderByLastUpdatedDesc(
            organizationId, true, pageable);
        return lanePage.map(this::convertToDTO);
    }
    
    /**
     * Convert Lane entity to LaneDTO
     */
    public LaneDTO convertToDTO(Lane lane) {
        LaneDTO dto = new LaneDTO();
        dto.setLaneId(lane.getLaneId());
        dto.setFacilityId(lane.getFacilityId());
        dto.setOrganizationId(lane.getOrganizationId());
        dto.setPriority(lane.getPriority());
        dto.setIsActive(lane.getIsActive());
        dto.setCoverageType(lane.getCoverageType());
        dto.setZipRangeStart(lane.getZipRangeStart());
        dto.setZipRangeEnd(lane.getZipRangeEnd());
        dto.setZipPrefix(lane.getZipPrefix());
        dto.setState(lane.getState());
        dto.setCountry(lane.getCountry());
        dto.setCoveragePolygon(lane.getCoveragePolygon());
        dto.setLocation(lane.getLocation());
        dto.setMaxDistanceMiles(lane.getMaxDistanceMiles());
        dto.setTransitOptions(lane.getTransitOptions());
        return dto;
    }
    
    public Lane createLane(Lane lane) {
        log.info("Creating new lane for facility: {}, coverage: {}", lane.getFacilityId(), lane.getCoverageType());
        lane.setLastUpdated(LocalDateTime.now());
        return laneRepository.save(lane);
    }
    
    public Optional<Lane> getLaneById(String id) {
        log.debug("Fetching lane by id: {}", id);
        return laneRepository.findById(id);
    }
    
    public List<Lane> getAllLanes() {
        log.debug("Fetching all lanes");
        return laneRepository.findAll();
    }
    
    public List<Lane> getLanesByFacility(String facilityId) {
        log.debug("Fetching lanes for facility: {}", facilityId);
        return laneRepository.findByFacilityId(facilityId);
    }
    
    public List<Lane> getActiveLanesByFacility(String facilityId) {
        log.debug("Fetching active lanes for facility: {}", facilityId);
        return laneRepository.findByFacilityIdAndIsActive(facilityId, true);
    }
    
    public Lane updateLane(String id, Lane laneUpdate) {
        log.info("Updating lane: {}", id);
        return laneRepository.findById(id)
            .map(existingLane -> {
                if (laneUpdate.getFacilityId() != null) {
                    existingLane.setFacilityId(laneUpdate.getFacilityId());
                }
                if (laneUpdate.getPriority() != null) {
                    existingLane.setPriority(laneUpdate.getPriority());
                }
                if (laneUpdate.getIsActive() != null) {
                    existingLane.setIsActive(laneUpdate.getIsActive());
                }
                if (laneUpdate.getCoverageType() != null) {
                    existingLane.setCoverageType(laneUpdate.getCoverageType());
                }
                if (laneUpdate.getZipRangeStart() != null) {
                    existingLane.setZipRangeStart(laneUpdate.getZipRangeStart());
                }
                if (laneUpdate.getZipRangeEnd() != null) {
                    existingLane.setZipRangeEnd(laneUpdate.getZipRangeEnd());
                }
                if (laneUpdate.getZipPrefix() != null) {
                    existingLane.setZipPrefix(laneUpdate.getZipPrefix());
                }
                if (laneUpdate.getState() != null) {
                    existingLane.setState(laneUpdate.getState());
                }
                if (laneUpdate.getCountry() != null) {
                    existingLane.setCountry(laneUpdate.getCountry());
                }
                if (laneUpdate.getCoveragePolygon() != null) {
                    existingLane.setCoveragePolygon(laneUpdate.getCoveragePolygon());
                }
                if (laneUpdate.getLocation() != null) {
                    existingLane.setLocation(laneUpdate.getLocation());
                }
                if (laneUpdate.getMaxDistanceMiles() != null) {
                    existingLane.setMaxDistanceMiles(laneUpdate.getMaxDistanceMiles());
                }
                if (laneUpdate.getTransitOptions() != null) {
                    existingLane.setTransitOptions(laneUpdate.getTransitOptions());
                }
                existingLane.setLastUpdated(LocalDateTime.now());
                return laneRepository.save(existingLane);
            })
            .orElseThrow(() -> new RuntimeException("Lane not found with id: " + id));
    }
    
    public void deleteLane(String id) {
        log.info("Deleting lane: {}", id);
        laneRepository.deleteById(id);
    }
    
    /**
     * Find matching lanes based on destination location (zip code, state, or coordinates)
     */
    public List<Lane> findMatchingLanes(String facilityId, String destinationZip, String destinationState, String destinationCountry) {
        log.debug("Finding matching lanes for facility: {}, destination zip: {}, state: {}, country: {}", 
            facilityId, destinationZip, destinationState, destinationCountry);
        
        List<Lane> activeLanes = laneRepository.findByFacilityIdAndIsActiveOrderByPriorityAsc(facilityId, true);
        
        return activeLanes.stream()
            .filter(lane -> matchesDestination(lane, destinationZip, destinationState, destinationCountry))
            .collect(Collectors.toList());
    }
    
    /**
     * Check if a lane's coverage matches the destination
     */
    private boolean matchesDestination(Lane lane, String zip, String state, String country) {
        if (lane.getCoverageType() == null) {
            return false;
        }
        
        switch (lane.getCoverageType()) {
            case ZIP_RANGE:
                return matchesZipRange(lane, zip);
            case STATE:
                return matchesStateOrCountry(lane, state, country);
            case POLYGON:
                // For polygon matching, you would need coordinates
                // This would require geospatial query implementation
                log.warn("POLYGON coverage type matching not implemented in this method");
                return false;
            default:
                return false;
        }
    }
    
    private boolean matchesZipRange(Lane lane, String zip) {
        if (zip == null) {
            return false;
        }
        
        // Check zip prefix first if available
        if (lane.getZipPrefix() != null && !lane.getZipPrefix().isEmpty()) {
            if (zip.startsWith(lane.getZipPrefix())) {
                return true;
            }
        }
        
        // Check zip range
        if (lane.getZipRangeStart() != null && lane.getZipRangeEnd() != null) {
            return zip.compareTo(lane.getZipRangeStart()) >= 0 
                && zip.compareTo(lane.getZipRangeEnd()) <= 0;
        }
        
        return false;
    }
    
    private boolean matchesStateOrCountry(Lane lane, String state, String country) {
        // Check state match
        if (state != null && lane.getState() != null && !lane.getState().isEmpty()) {
            boolean stateMatch = lane.getState().stream()
                .anyMatch(s -> s.equalsIgnoreCase(state));
            if (stateMatch) {
                return true;
            }
        }
        
        // Check country match
        if (country != null && lane.getCountry() != null && !lane.getCountry().isEmpty()) {
            return lane.getCountry().stream()
                .anyMatch(c -> c.equalsIgnoreCase(country));
        }
        
        return false;
    }
    
    /**
     * Find the best transit option from matching lanes
     */
    public Optional<TransitOption> findBestTransitOption(
            String facilityId, 
            String destinationZip, 
            String destinationState, 
            String destinationCountry) {
        
        log.info("Finding best transit option for facility: {}", facilityId);
        
        List<Lane> matchingLanes = findMatchingLanes(facilityId, destinationZip, destinationState, destinationCountry);
        
        if (matchingLanes.isEmpty()) {
            log.warn("No matching lanes found");
            return Optional.empty();
        }
        
        // Get the highest priority lane (lowest priority number)
        Lane bestLane = matchingLanes.get(0);
        log.debug("Selected lane: {} (priority: {})", bestLane.getLaneId(), bestLane.getPriority());
        
        if (bestLane.getTransitOptions() == null || bestLane.getTransitOptions().isEmpty()) {
            log.warn("Lane {} has no transit options", bestLane.getLaneId());
            return Optional.empty();
        }
        
        // Select transit option by rank (lowest rank value = highest preference)
        return bestLane.getTransitOptions().stream()
            .filter(opt -> opt.getIsActive() != null && opt.getIsActive())
            .min(Comparator.comparing(TransitOption::getRank));
    }
    
    /**
     * Get all active transit options for a lane, sorted by rank
     */
    public List<TransitOption> getTransitOptions(String laneId) {
        return getLaneById(laneId)
            .map(Lane::getTransitOptions)
            .orElse(List.of())
            .stream()
            .filter(opt -> opt.getIsActive() != null && opt.getIsActive())
            .sorted(Comparator.comparing(TransitOption::getRank))
            .collect(Collectors.toList());
    }
}