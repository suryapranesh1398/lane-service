package com.rapid.oms.lane.repository;

import com.rapid.oms.lane.model.Lane;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface LaneRepository extends MongoRepository<Lane, String> {
    
    /**
     * Find all active lanes for a facility, ordered by priority
     */
    List<Lane> findByFacilityIdAndIsActiveOrderByPriorityAsc(String facilityId, Boolean isActive);
    
    /**
     * Find lanes by facility ID
     */
    List<Lane> findByFacilityId(String facilityId);
    
    /**
     * Find lanes by facility ID and organization ID
     */
    List<Lane> findByFacilityIdAndOrganizationId(String facilityId, String organizationId);
    
    /**
     * Find active lanes by facility ID
     */
    List<Lane> findByFacilityIdAndIsActive(String facilityId, Boolean isActive);
    
    /**
     * Find lanes by priority
     */
    List<Lane> findByPriority(Integer priority);
    
    /**
     * Find all active lanes ordered by priority
     */
    List<Lane> findByIsActiveOrderByPriorityAsc(Boolean isActive);
    
    /**
     * Find lanes by zip range
     */
    @Query("{ 'coverageType': 'ZIP_RANGE', 'zipPrefix': { $regex: ?0, $options: 'i' }, 'isActive': ?1 }")
    List<Lane> findByZipPrefixAndIsActive(String zipPrefixPattern, Boolean isActive);
    
    /**
     * Find lanes by state
     */
    @Query("{ 'coverageType': 'STATE', 'state': { $in: ?0 }, 'isActive': ?1 }")
    List<Lane> findByStateInAndIsActive(List<String> states, Boolean isActive);
    
    /**
     * Find lanes by country
     */
    @Query("{ 'coverageType': 'COUNTRY', 'country': { $in: ?0 }, 'isActive': ?1 }")
    List<Lane> findByCountryInAndIsActive(List<String> countries, Boolean isActive);
    
    /**
     * Check if lane exists by facilityId, priority, and organizationId (composite key)
     */
    boolean existsByFacilityIdAndPriorityAndOrganizationId(String facilityId, Integer priority, String organizationId);
    
    /**
     * Find lane by facilityId, priority, and organizationId (composite key)
     */
    Optional<Lane> findByFacilityIdAndPriorityAndOrganizationId(String facilityId, Integer priority, String organizationId);
    
    /**
     * Find lane by laneId and organizationId
     */
    Optional<Lane> findByLaneIdAndOrganizationId(String laneId, String organizationId);
    
    /**
     * Check if lane exists by laneId and organizationId
     */
    boolean existsByLaneIdAndOrganizationId(String laneId, String organizationId);
    
    /**
     * Find all active lanes for an organization with pagination (sorted by lastUpdated)
     */
    Page<Lane> findByOrganizationIdAndIsActiveOrderByLastUpdatedDesc(String organizationId, Boolean isActive, Pageable pageable);
    
    /**
     * Find all lanes for an organization with pagination
     */
    Page<Lane> findByOrganizationIdOrderByLastUpdatedDesc(String organizationId, Pageable pageable);
    
    /**
     * Find all active lanes for an organization
     */
    List<Lane> findByOrganizationIdAndIsActive(String organizationId, Boolean isActive);
    
    /**
     * Find lane by transit code (for uniqueness validation)
     */
    @Query("{ 'transitOptions.transitCode': { $regex: ?0, $options: 'i' } }")
    List<Lane> findByTransitCode(String transitCode);
    
    /**
     * Count lanes by facility and organization
     */
    long countByFacilityIdAndOrganizationId(String facilityId, String organizationId);
}
