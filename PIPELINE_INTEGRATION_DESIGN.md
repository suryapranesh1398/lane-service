# Lane Service Pipeline Integration - Design Document

## 1. Overview

This document outlines the design for integrating lane-service with the pipeline framework, following the same patterns established in item-service. The integration will enable asynchronous lane data ingestion, validation, enrichment, persistence, and event emission through a configurable multi-stage pipeline.

---

## 2. Architecture Principles

### 2.1 Separation of Concerns

- **MetadataValidator**: Handles schema-level validation (data types, required fields, formats)
- **Business Validation Service**: Handles domain-specific business rules and cross-service validations
- **Rule Engine**: Executes configurable validation rules from MongoDB

### 2.2 Validation Strategy

We'll implement a **three-layer validation approach**:

1. **Schema Validation** (MetadataValidator) - Fast, configuration-driven
2. **Business Validation** (LaneValidationService) - Domain logic, synchronous checks with graceful degradation
3. **Rule-based Validation** (RuleEngine) - Configurable rules from database

**Graceful Validation Policy**:
- If external service (organization/facility/country) is unavailable or doesn't exist, **PASS validation**
- Log warning for monitoring
- Proceed with lane creation (eventual consistency model)
- Validation errors are only thrown for malformed data, not missing services

---

## 3. Component Architecture

### 3.1 Pipeline Components (5 Required)

```
Message Broker (RabbitMQ/Kafka/SQS)
    ↓
[1] LaneIngestComponent
    ↓
[2] LaneValidationComponent
    ↓
[3] LaneEnrichComponent
    ↓
[4] LanePersistentComponent
    ↓
[5] LaneEventComponent
    ↓
Completion / DLQ
```

---

## 4. Validation Design

### 4.1 Current MetadataValidator Capabilities

**Location**: `pipeline/src/main/java/com/rapid/oms/pipeline/engine/MetadataValidator.java`

**Current Features**:
- Schema validation (required fields, data types)
- String validation (min/max length, regex patterns)
- Numeric validation (min/max values, scale)
- Enum validation (allowed values)
- Nested object validation
- Array validation with item schemas
- Date format validation

**Current Limitations**:
- No cross-service validation (organization, facility, state, country)
- No referential integrity checks
- No business rule validation

### 4.2 Proposed Validation Architecture

#### Option A: Extend MetadataValidator (NOT RECOMMENDED)

**Pros**:
- Centralized validation logic
- Reusable across all entities

**Cons**:
- Violates Single Responsibility Principle
- Creates tight coupling to business services
- Makes pipeline framework dependent on microservices
- Harder to test in isolation
- Every microservice would need to configure external service dependencies

#### Option B: Service-Specific Business Validation (RECOMMENDED) ✅

**Pros**:
- Maintains separation of concerns
- Pipeline framework remains generic and reusable
- Each microservice owns its business validation logic
- Easier to test and mock external dependencies
- Clear responsibility boundaries

**Cons**:
- Slight duplication of validation orchestration code across services

---

## 5. Recommended Design: Business Validation Service

### 5.1 LaneValidationService Design

**Location**: `lane-service/src/main/java/com/rapid/oms/lane/service/LaneValidationService.java`

**Responsibilities**:
1. Cross-service validations (organization, facility, state, country)
2. Lane-specific business rules
3. Aggregate validation results

**Dependencies**:
- RestTemplate or WebClient for HTTP calls
- CircuitBreaker for resilience (optional)

### 5.2 Validation Flow

```
LaneValidationComponent
    ↓
1. MetadataValidator.validate(entityType, payload)
   - Schema validation
   - Data type checks
   - Required fields
   - Format validation
    ↓
2. LaneValidationService.validateBusiness(payload)
   - organizationId exists? → Call Organization Service
   - facilityId exists? → Call Facility Service  
   - country valid? → Validate against reference data
   - state valid for country? → Validate reference data
   - Transit option carriers valid?
   - Priority conflicts?
   - Postal code range overlaps?
    ↓
3. RuleEngine.executeRules(assignedRuleIds, payload)
   - Custom validation rules from database
   - Configurable per organization/tenant
    ↓
If ALL pass → Next stage
If ANY fail → DLQ with detailed errors
```

---

## 6. Cross-Service Validation Details

### 6.1 Organization Validation

**Field**: `organization` (required)

**Validation**:
```java
GET /api/organizations/{organizationId}
Response: 
  - 200 OK → Valid
  - 404 Not Found → Invalid
  - 5xx → Retry with circuit breaker
```

**Error Handling**:
- Cache valid organizations for performance (optional optimization)
- If org service is unavailable: **Log warning and PASS validation** ✅
- If org service returns 404: **Log warning and PASS validation** ✅  
- Only fail if payload is malformed (wrong data type, missing required field)
- **Graceful degradation** ensures lane creation always succeeds when data structure is valid

### 6.2 Facility Validation

**Fields**: 
- `originCriteria.values[]` (when type = FACILITY_ID)
- `destinationCriteria.values[]` (when type = FACILITY_ID)

**Validation**:
```java
POST /api/facilities/validate
Body: {
  "facilityIds": ["ABC", "DEF", "XYZ"],
  "organizationId": "AMZN-US"
}
Response: {
  "validFacilities": ["ABC", "DEF"],
  "invalidFacilities": ["XYZ"]
}
```

**Logic**:
- Only validate if `LocationType = FACILITY_ID`
- Validate all facility IDs in one batch call
- If facility service is unavailable: **Log warning and PASS validation** ✅
- If facility service returns invalid facilities: **Log warning and PASS validation** ✅
- Allows lane creation even with unvalidated facility IDs

### 6.3 Country Validation

**Fields**:
- `destinationCriteria.values[]` (when type = COUNTRY)
- `destinationCriteria.country` (context field)
- `originCriteria.country` (context field)

**Validation Options**:

**Using Reference Service** (REQUIRED)
```java
GET /api/reference/countries/{countryCode}
Response: 
  - 200 OK → Valid country
  - 404 Not Found → Invalid or service unavailable
  - 5xx → Service unavailable
```

**Error Handling**:
- If reference service is unavailable: **Log warning and PASS validation** ✅
- If country code returns 404: **Log warning and PASS validation** ✅
- No static reference data - all validation via service calls
- Cache valid countries for performance (optional, with TTL)

### 6.4 State Validation

**Fields**:
- `destinationCriteria.values[]` (when type = STATE)

**Validation**:
```java
GET /api/reference/states/{stateCode}?country={countryCode}
Response:
  - 200 OK → Valid state for country
  - 404 Not Found → Invalid or service unavailable
```

**Logic**:
- If `destinationCriteria.country` is provided, validate states belong to that country via service call
- If reference service is unavailable: **Log warning and PASS validation** ✅
- If state returns 404: **Log warning and PASS validation** ✅
- No static reference data - all validation via service calls
- If country is null, skip state validation

---

## 7. Business Validation Rules

### 7.1 Lane-Specific Validations

1. **Priority Conflicts**
   - Check if another active lane exists with same priority for same organization
   - Rule: Within same organization, priorities should be unique for non-catchAll lanes

2. **Postal Code Range Overlaps**
   - For POSTAL_CODE type criteria, check if range overlaps with existing lanes
   - Rule: Overlapping postal code ranges with same priority may cause ambiguity

3. **Transit Option Validations**
   - All ranks must be unique within a lane
   - Cost and time must be positive
   - Carrier codes must be valid (static list or service call)

4. **Circular Route Detection**
   - Check if origin and destination are identical
   - For FACILITY_ID types, ensure no circular routing

5. **LocationCriteria Consistency**
   - If type = POSTAL_CODE, either `values[]` OR `postalCodeStart/End` must be provided
   - If `postalCodeStart` provided, `postalCodeEnd` must also be provided
   - Validate `postalCodeStart <= postalCodeEnd`

---

## 8. Component Specifications

### 8.1 LaneIngestComponent

**Package**: `com.rapid.oms.lane.component`  
**Extends**: `AbstractIngestComponent`  
**Component ID**: `"lane-ingest"`

**Queue Name**: `lane.ingest.queue` (for RabbitMQ) or `lane-ingest-topic` (for Kafka)

**Responsibilities**:
- Register with MessageListenerRegistry
- Receive lane payloads from configured broker
- Trigger pipeline execution via `executeIngest(payload)`

**Configuration**:
- Reads broker config from ComponentDefinition in MongoDB
- Supports RabbitMQ, Kafka, AWS SQS, Google Pub/Sub

**Queue Naming Convention**:
```
RabbitMQ: lane.ingest.queue
Kafka:    lane-ingest-topic
SQS:      lane-ingest-queue
Pub/Sub:  lane-ingest-topic
```

### 8.2 LaneValidationComponent

**Package**: `com.rapid.oms.lane.component`  
**Extends**: `AbstractStageComponent`  
**Component ID**: `"lane-validate"`

**Queue Name**: `lane.validation.queue` (RabbitMQ) or `lane-validation-topic` (Kafka)

**Dependencies**:
- `MetadataValidator` (framework)
- `LaneValidationService` (lane-service)
- `RuleEngine` (framework)

**Process Flow**:
```java
1. updateEntityStatus(entityId, EntityStatus.VALIDATING)
2. metadataValidator.validate("Lane", payload)
   → If failed: handleValidationFailure() → throw ValidationException
3. laneValidationService.validateBusiness(payload)
   → If failed: handleValidationFailure() → throw ValidationException
4. ruleEngine.executeRulesByIds(assignedRuleIds, "Lane", payload)
   → If failed: handleValidationFailure() → throw ValidationException
5. payload.put("_validationStatus", "PASSED")
```

### 8.3 LaneEnrichComponent

**Package**: `com.rapid.oms.lane.component`  
**Extends**: `AbstractStageComponent`  
**Component ID**: `"lane-enrich"`

**Queue Name**: `lane.enrich.queue` (RabbitMQ) or `lane-enrich-topic` (Kafka)

**Responsibilities**:
- Execute enrichment rules from RuleEngine
- Apply SET_FIELD actions
- Calculate derived fields
- Set defaults

**Enrichment Examples**:
1. Auto-generate `routeName` if not provided: `"{organization}-{originType}-{destinationType}"`
2. Set default `catchAll = false` if not provided
3. Calculate `effectiveDate` and `expiryDate` if configured
4. Normalize carrier codes to uppercase
5. Sort transit options by rank

### 8.4 LanePersistentComponent

**Package**: `com.rapid.oms.lane.component`  
**Extends**: `AbstractStageComponent`  
**Component ID**: `"lane-save"`

**Queue Name**: `lane.save.queue` (RabbitMQ) or `lane-save-topic` (Kafka)

**Dependencies**:
- `LaneSaveService` (lane-service)
- `ObjectMapper`

**Responsibilities**:
- Delegate persistence to LaneSaveService
- Update entity status
- Handle idempotency
- Detect changes

**Process Flow**:
```java
1. updateEntityStatus(entityId, EntityStatus.PERSISTING)
2. laneSaveService.saveLane(payload)
   → Idempotency check
   → Change detection
   → Save to MongoDB
3. updateEntityStatus(entityId, EntityStatus.COMPLETED)
4. payload.put("_persistenceStatus", "SUCCESS")
```

### 8.5 LaneEventComponent

**Package**: `com.rapid.oms.lane.component`  
**Extends**: `AbstractStageComponent`  
**Component ID**: `"lane-event"`

**Queue Name**: `lane.event.queue` (RabbitMQ) or `lane-event-topic` (Kafka)

**Responsibilities**:
- Execute post-persistence rules
- Emit events via EMIT_EVENT actions
- Notify downstream systems

**Events to Emit**:
1. `lane.created` - New lane added
2. `lane.updated` - Lane configuration changed
3. `lane.activated` - Lane set to active
4. `lane.deactivated` - Lane set to inactive
5. `lane.deleted` - Lane removed
6. `lane.priority.changed` - Priority updated
7. `lane.transit.updated` - Transit options modified

---

## 9. Service Layer Specifications

### 9.1 LaneValidationService

**Location**: `com.rapid.oms.lane.service.LaneValidationService`

```java
@Service
public class LaneValidationService {
    
    // External service clients
    private final RestTemplate restTemplate;
    private final String organizationServiceUrl;
    private final String facilityServiceUrl;
    private final String referenceServiceUrl;
    
    // Optional caching for performance
    private final Cache<String, Boolean> organizationCache;
    private final Cache<String, Boolean> countryCache;
    
    /**
     * Validate business rules for lane
     */
    public BusinessValidationResult validateBusiness(Map<String, Object> payload) {
        BusinessValidationResult result = new BusinessValidationResult();
        
        // 1. Validate organization exists
        validateOrganization(payload, result);
        
        // 2. Validate facilities (if FACILITY_ID type)
        validateFacilities(payload, result);
        
        // 3. Validate country codes
        validateCountries(payload, result);
        
        // 4. Validate states
        validateStates(payload, result);
        
        // 5. Validate transit options
        validateTransitOptions(payload, result);
        
        // 6. Validate priority conflicts
        validatePriorityConflicts(payload, result);
        
        // 7. Validate postal code ranges
        validatePostalCodeRanges(payload, result);
        
        return result;
    }
    
    private void validateOrganization(Map<String, Object> payload, 
                                      BusinessValidationResult result) {
        String orgId = (String) payload.get("organization");
        if (orgId == null) return; // Already validated by metadata
        
        try {
            ResponseEntity<Void> response = restTemplate.getForEntity(
                organizationServiceUrl + "/api/organizations/" + orgId,
                Void.class
            );
            
            if (response.getStatusCode() == HttpStatus.OK) {
                log.debug("Organization validated: {}", orgId);
                // Cache successful validation
                if (organizationCache != null) {
                    organizationCache.put(orgId, true);
                }
            }
        } catch (HttpClientErrorException.NotFound e) {
            // Organization not found - LOG WARNING and PASS
            log.warn("Organization not found (passing validation): {}", orgId);
            result.addWarning("organization", 
                "Organization could not be verified: " + orgId);
        } catch (Exception e) {
            // Service unavailable - LOG WARNING and PASS
            log.warn("Organization service unavailable (passing validation): {}", 
                e.getMessage());
            result.addWarning("organization", 
                "Organization service unavailable, skipping validation");
        }
    }
    
    // ... other validation methods
}
```

### 9.2 LaneSaveService

**Location**: `com.rapid.oms.lane.service.LaneSaveService`

**Responsibilities**:
- Idempotency: Check if lane with same criteria already exists
- Change detection: Compare with existing lane
- Field mapping: Convert payload to Lane entity
- Audit fields: Set createdAt, updatedAt, createdBy, updatedBy

**Key Methods**:
```java
public Lane saveLane(Map<String, Object> payload)
public boolean isDuplicate(Lane lane)
public boolean hasChanges(Lane existing, Lane incoming)
```

### 9.3 LaneProcessingService

**Location**: `com.rapid.oms.lane.service.LaneProcessingService`

**Purpose**: Programmatic API to trigger pipeline

**Methods**:
```java
public String processLane(Map<String, Object> payload)
public List<String> bulkProcessLanes(List<Map<String, Object>> payloads)
```

---

## 10. MongoDB Seed Data Requirements

### 10.1 entity-metadata.json

Define Lane entity structure:
```json
{
  "entityType": "Lane",
  "fields": [
    {
      "name": "organization",
      "dataType": "string",
      "required": true,
      "maxLength": 100
    },
    {
      "name": "routeName",
      "dataType": "string",
      "required": true,
      "maxLength": 200
    },
    {
      "name": "priority",
      "dataType": "integer",
      "required": true,
      "minValue": 1,
      "maxValue": 999
    },
    {
      "name": "catchAll",
      "dataType": "boolean",
      "required": false
    },
    {
      "name": "originCriteria",
      "dataType": "object",
      "required": true,
      "nestedFields": [...]
    },
    {
      "name": "destinationCriteria",
      "dataType": "object",
      "required": true,
      "nestedFields": [...]
    },
    {
      "name": "transitOptions",
      "dataType": "array",
      "required": false,
      "arrayItemSchema": {...}
    },
    {
      "name": "active",
      "dataType": "boolean",
      "required": false
    }
  ]
}
```

### 10.2 component-definitions.json

Define all 5 components with broker configurations

### 10.3 pipeline-configurations.json

Define lane processing pipeline with 5 stages

### 10.4 broker-configurations.json

RabbitMQ/Kafka configurations for lane components

### 10.5 rule-configurations.json (Optional)

Custom validation and enrichment rules

---

## 11. Configuration Updates

### 11.1 LaneServiceApplication.java

```java
@SpringBootApplication(scanBasePackages = {
    "com.rapid.oms.lane",
    "com.rapid.oms.common",
    "com.rapid.oms.pipeline"  // Add pipeline framework
})
@EnableMongoRepositories(basePackages = {
    "com.rapid.oms.lane.repository",
    "com.rapid.oms.pipeline.metadata.repository"  // Pipeline repos
})
public class LaneServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(LaneServiceApplication.class, args);
    }
}
```

### 11.2 application.properties

```properties
# External Service URLs
organization.service.url=http://localhost:8083
facility.service.url=http://localhost:8084

# Pipeline Framework
pipeline.service.enabled=true
pipeline.metadata.collection=entity_metadata

# Message Broker (if using RabbitMQ)
spring.rabbitmq.host=${SPRING_RABBITMQ_HOST:localhost}
spring.rabbitmq.port=${SPRING_RABBITMQ_PORT:5672}
```

### 11.3 pom.xml Dependencies

Add pipeline framework dependency:
```xml
<dependency>
    <groupId>com.rapid.oms.pipeline</groupId>
    <artifactId>pipeline</artifactId>
    <version>1.0-SNAPSHOT</version>
</dependency>
```

---

## 12. Error Handling Strategy

### 12.1 Validation Failures

- **Schema validation fails** → DLQ with detailed field errors
- **Business validation fails** → DLQ with specific business error codes
- **Rule validation fails** → DLQ with rule execution results

### 12.2 Service Unavailability

- **Organization service down** → Log warning, PASS validation, proceed ✅
- **Facility service down** → Log warning, PASS validation, proceed ✅
- **Reference service down** → Log warning, PASS validation, proceed ✅
- **Any external service unavailable** → Graceful degradation with warnings
- **Only fail on malformed payload data** → Invalid data types, missing required fields

### 12.3 Persistence Failures

- **MongoDB connection lost** → Retry with exponential backoff
- **Duplicate key** → Check if idempotent, return success if identical
- **Constraint violation** → DLQ with database error details

---

## 13. Testing Strategy

### 13.1 Unit Tests

- Each component in isolation
- Mock dependencies (MetadataValidator, RuleEngine, services)
- Validation service with mock RestTemplate

### 13.2 Integration Tests

- End-to-end pipeline flow
- With embedded MongoDB
- With test message broker (embedded RabbitMQ)

### 13.3 Contract Tests

- Organization service contract
- Facility service contract
- Reference data format contracts

---

## 14. Performance Considerations

### 14.1 Caching Strategy

- Cache valid organizations (TTL: 1 hour) - Optional optimization
- Cache valid countries (TTL: 1 hour) - Optional optimization
- Cache valid states per country (TTL: 1 hour) - Optional optimization
- Caching is optional - validation passes even without cache
- Cache only successful validations, not failures

### 14.2 Batch Validations

- Validate multiple facilities in one call
- Batch postal code range checks

### 14.3 Circuit Breaker

- Protect external service calls
- Fail fast on repeated failures
- Fallback strategies

---

## 15. Deployment Considerations

### 15.1 Service Discovery

- Use service registry (Eureka, Consul) if available
- Or configure URLs via environment variables

### 15.2 Secrets Management

- Store service credentials in vault
- Use Spring Cloud Config for centralized configuration

### 15.3 Monitoring

- Track validation failure rates
- Monitor external service call latencies
- Alert on high DLQ volume

---

## 16. Implementation Phases

### Phase 1: Core Components (Week 1)
- LaneIngestComponent
- LaneValidationComponent with MetadataValidator only
- LanePersistentComponent
- Basic MongoDB seed data

### Phase 2: Business Validation (Week 2)
- LaneValidationService with organization validation
- Facility validation
- Country/state validation
- Transit option validation

### Phase 3: Enrichment & Events (Week 3)
- LaneEnrichComponent
- LaneEventComponent
- Rule configurations
- Event emission

### Phase 4: Optimization (Week 4)
- Caching layer
- Circuit breaker
- Performance tuning
- Comprehensive testing

---

## 17. Decision Summary

### ✅ Recommended Approach

1. **Keep MetadataValidator generic** - No business logic
2. **Create LaneValidationService** - Owns all business validations with graceful degradation
3. **Use RestTemplate/WebClient** - For cross-service calls
4. **Implement optional caching** - For performance optimization
5. **Graceful validation** - Pass when external services unavailable ✅
6. **Use service calls only** - No static reference data for countries/states ✅
7. **Queue naming convention** - Follow pattern: lane.ingest.queue, lane.validation.queue, etc. ✅

### ❌ Not Recommended

1. Extending MetadataValidator with business logic
2. Embedding external service URLs in pipeline framework
3. Eventual consistency for critical validations
4. Inline validation logic in components

---

## 18. Questions Resolved

1. **Should we fail fast or continue when organization service is down?**
   - ✅ **RESOLVED**: Pass validation with warning (graceful degradation)

2. **Should we use static reference data or service calls?**
   - ✅ **RESOLVED**: Service calls only, no static data

3. **Queue naming convention?**
   - ✅ **RESOLVED**: Use pattern: lane.ingest.queue, lane.validation.queue, lane.enrich.queue, lane.save.queue, lane.event.queue

4. **Should we validate carrier codes against a service or static list?**
   - Recommendation: Service call if carrier service exists, otherwise pass

5. **How should we handle postal code range overlaps?**
   - Recommendation: Warning only, not blocking

6. **Should we cache validation results?**
   - Recommendation: Optional optimization, not required

7. **Do we need bulk lane import API?**
   - Recommendation: Phase 2 feature

---

## 19. Next Steps

1. **Review this design document**
2. **Answer open questions**
3. **Create detailed task breakdown**
4. **Begin Phase 1 implementation**

---

**Document Version**: 1.0  
**Last Updated**: 2026-02-04  
**Author**: AI Assistant  
**Status**: Draft - Pending Review
