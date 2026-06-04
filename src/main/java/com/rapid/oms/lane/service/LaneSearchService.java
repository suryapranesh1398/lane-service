package com.rapid.oms.lane.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rapid.oms.common.dto.SearchRequest;
import com.rapid.oms.common.dto.SearchResponse;
import com.rapid.oms.lane.model.Lane;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Service for handling lane search operations.
 * Supports query-based searching with pagination, sorting, and field projection.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class LaneSearchService {
    
    private final MongoTemplate mongoTemplate;
    private final ObjectMapper objectMapper;
    
    // Pattern for parsing query conditions: fieldName operator value
    private static final Pattern QUERY_PATTERN = Pattern.compile(
        "([a-zA-Z_.\\[\\]0-9]+)\\s*(=|!=|>|<|>=|<=|like|in)\\s*([^\\s]+|'[^']*'|\"[^\"]*\")",
        Pattern.CASE_INSENSITIVE
    );
    
    /**
     * Search lanes based on search request
     * 
     * @param searchRequest The search request with query, pagination, and projection
     * @param organizationId The organization ID for filtering
     * @return SearchResponse with paginated results
     */
    public SearchResponse<Map<String, Object>> search(SearchRequest searchRequest, String organizationId) {
        long startTime = System.currentTimeMillis();
        
        try {
            log.info("Executing lane search for org: {} with query: {}", 
                organizationId, searchRequest.getQuery());
            
            // Build MongoDB query
            Query query = buildQuery(searchRequest, organizationId);
            
            // Get total count for pagination
            long totalCount = mongoTemplate.count(query, Lane.class);
            
            // Apply pagination
            int page = searchRequest.getPageNumber() != null ? searchRequest.getPageNumber() : 0;
            int size = searchRequest.getSize() != null ? searchRequest.getSize() : 20;
            size = Math.min(size, 1000); // Cap at 1000
            
            // Apply sorting
            Sort sort = parseSort(searchRequest.getSort());
            Pageable pageable = PageRequest.of(page, size, sort);
            query.with(pageable);
            
            // Execute query
            List<Lane> lanes = mongoTemplate.find(query, Lane.class);
            
            // Apply template projection if specified
            List<Map<String, Object>> data = applyProjection(lanes, searchRequest.getTemplate());
            
            long queryTime = System.currentTimeMillis() - startTime;
            
            log.info("Lane search completed: {} results in {}ms", data.size(), queryTime);
            
            return SearchResponse.success(data, totalCount, page, size, queryTime);
            
        } catch (Exception e) {
            log.error("Lane search failed: {}", e.getMessage(), e);
            return SearchResponse.error("Search failed: " + e.getMessage(), "SEARCH_ERROR", e);
        }
    }
    
    /**
     * Build MongoDB query from search request
     */
    private Query buildQuery(SearchRequest searchRequest, String organizationId) {
        Query query = new Query();
        
        // Always filter by organization
        query.addCriteria(Criteria.where("organizationId").is(organizationId));
        
        // Add active filter unless explicitly including inactive
        if (!Boolean.TRUE.equals(searchRequest.getIncludeInactive())) {
            query.addCriteria(Criteria.where("isActive").is(true));
        }
        
        // Parse and add query conditions
        if (searchRequest.getQuery() != null && !searchRequest.getQuery().isBlank()) {
            List<Criteria> criteriaList = parseQuery(searchRequest.getQuery());
            for (Criteria criteria : criteriaList) {
                query.addCriteria(criteria);
            }
        }
        
        // Add simple filters if provided
        if (searchRequest.getFilters() != null && !searchRequest.getFilters().isEmpty()) {
            for (Map.Entry<String, Object> filter : searchRequest.getFilters().entrySet()) {
                query.addCriteria(Criteria.where(filter.getKey()).is(filter.getValue()));
            }
        }
        
        return query;
    }
    
    /**
     * Parse query string into Criteria objects
     */
    private List<Criteria> parseQuery(String queryString) {
        List<Criteria> criteriaList = new ArrayList<>();
        
        // Split by 'and' (case insensitive)
        String[] conditions = queryString.split("(?i)\\s+and\\s+");
        
        for (String condition : conditions) {
            Matcher matcher = QUERY_PATTERN.matcher(condition.trim());
            
            if (matcher.find()) {
                String field = matcher.group(1);
                String operator = matcher.group(2).toLowerCase();
                String value = matcher.group(3);
                
                // Remove quotes from value if present
                value = value.replaceAll("^['\"]|['\"]$", "");
                
                Criteria criteria = buildCriteria(field, operator, value);
                if (criteria != null) {
                    criteriaList.add(criteria);
                }
            }
        }
        
        return criteriaList;
    }
    
    /**
     * Build Criteria from field, operator, and value
     */
    private Criteria buildCriteria(String field, String operator, String value) {
        // Map field name to actual MongoDB field (handle nested fields)
        String mongoField = mapFieldName(field);
        
        switch (operator) {
            case "=":
                // Try to parse as number, boolean, or keep as string
                Object parsedValue = parseValue(value);
                return Criteria.where(mongoField).is(parsedValue);
                
            case "!=":
                return Criteria.where(mongoField).ne(parseValue(value));
                
            case ">":
                return Criteria.where(mongoField).gt(parseNumberValue(value));
                
            case "<":
                return Criteria.where(mongoField).lt(parseNumberValue(value));
                
            case ">=":
                return Criteria.where(mongoField).gte(parseNumberValue(value));
                
            case "<=":
                return Criteria.where(mongoField).lte(parseNumberValue(value));
                
            case "like":
                return Criteria.where(mongoField).regex(value, "i");
                
            case "in":
                // Parse comma-separated values
                String[] values = value.split(",");
                List<Object> inValues = new ArrayList<>();
                for (String v : values) {
                    inValues.add(parseValue(v.trim()));
                }
                return Criteria.where(mongoField).in(inValues);
                
            default:
                log.warn("Unknown operator: {}", operator);
                return null;
        }
    }
    
    /**
     * Map field names that might have different names in the request vs MongoDB
     */
    private String mapFieldName(String field) {
        // Handle common field mappings
        switch (field.toLowerCase()) {
            case "laneid":
                return "laneId";
            case "facilityid":
                return "facilityId";
            case "organizationid":
            case "organisationid":
                return "organizationId";
            case "coveragetype":
                return "coverageType";
            case "transitoptions.carrierid":
                return "transitOptions.carrier";
            case "transitoptions.servicelevel":
                return "transitOptions.serviceLevel";
            default:
                return field;
        }
    }
    
    /**
     * Parse value string to appropriate type
     */
    private Object parseValue(String value) {
        // Boolean
        if ("true".equalsIgnoreCase(value)) return true;
        if ("false".equalsIgnoreCase(value)) return false;
        
        // Null
        if ("null".equalsIgnoreCase(value)) return null;
        
        // Number (try integer first, then double)
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e1) {
            try {
                return Double.parseDouble(value);
            } catch (NumberFormatException e2) {
                // Return as string
                return value;
            }
        }
    }
    
    /**
     * Parse value as number (for comparison operators)
     */
    private Number parseNumberValue(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e1) {
            try {
                return Double.parseDouble(value);
            } catch (NumberFormatException e2) {
                throw new IllegalArgumentException("Invalid number value: " + value);
            }
        }
    }
    
    /**
     * Parse sort string into Sort object
     */
    private Sort parseSort(String sortString) {
        if (sortString == null || sortString.isBlank()) {
            // Default sort by lastUpdated descending
            return Sort.by(Sort.Direction.DESC, "lastUpdated");
        }
        
        List<Sort.Order> orders = new ArrayList<>();
        String[] sortClauses = sortString.split(",");
        
        for (String clause : sortClauses) {
            String[] parts = clause.trim().split("\\s+");
            String field = parts[0].trim();
            String direction = parts.length > 1 ? parts[1].trim().toUpperCase() : "ASC";
            
            Sort.Direction dir = "DESC".equals(direction) ? Sort.Direction.DESC : Sort.Direction.ASC;
            orders.add(new Sort.Order(dir, mapFieldName(field)));
        }
        
        return Sort.by(orders);
    }
    
    /**
     * Apply template projection to filter response fields
     */
    private List<Map<String, Object>> applyProjection(List<Lane> lanes, Map<String, Object> template) {
        List<Map<String, Object>> result = new ArrayList<>();
        
        for (Lane lane : lanes) {
            Map<String, Object> laneMap = objectMapper.convertValue(
                lane, new TypeReference<Map<String, Object>>() {});
            
            if (template != null && !template.isEmpty()) {
                // Filter to only include fields in template
                Map<String, Object> projected = projectFields(laneMap, template);
                result.add(projected);
            } else {
                result.add(laneMap);
            }
        }
        
        return result;
    }
    
    /**
     * Project fields based on template
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> projectFields(Map<String, Object> source, Map<String, Object> template) {
        Map<String, Object> result = new LinkedHashMap<>();
        
        for (Map.Entry<String, Object> entry : template.entrySet()) {
            String key = entry.getKey();
            
            if (source.containsKey(key)) {
                Object sourceValue = source.get(key);
                Object templateValue = entry.getValue();
                
                if (templateValue instanceof Map && sourceValue instanceof Map) {
                    // Recursively project nested objects
                    result.put(key, projectFields(
                        (Map<String, Object>) sourceValue, 
                        (Map<String, Object>) templateValue));
                } else if (templateValue instanceof Map && sourceValue instanceof List) {
                    // Project each item in the list
                    List<Object> projectedList = new ArrayList<>();
                    for (Object item : (List<?>) sourceValue) {
                        if (item instanceof Map) {
                            projectedList.add(projectFields(
                                (Map<String, Object>) item, 
                                (Map<String, Object>) templateValue));
                        } else {
                            projectedList.add(item);
                        }
                    }
                    result.put(key, projectedList);
                } else {
                    result.put(key, sourceValue);
                }
            }
        }
        
        return result;
    }
}
