# Lane Model Restructuring Summary

## Overview
Successfully restructured the Lane model from an organization/route-based structure to a facility-based geographic coverage model. The new structure supports multiple coverage types (ZIP_RANGE, STATE, POLYGON) and embeds unlimited transit options directly in the lane document.

## Major Changes

### 1. Lane Model (`Lane.java`)

#### Removed Fields:
- `organization` - No longer tied to organization
- `routeName` - Lanes identified by facilityId and coverage
- `catchAll` - Coverage types handle this implicitly
- `originCriteria` - Origin is now the facility location
- `destinationCriteria` - Replaced with explicit coverage types
- `active` - Renamed to `isActive`
- `createdAt`, `updatedAt`, `createdBy`, `updatedBy` - Simplified to `lastUpdated`

#### Added Fields:
- `facilityId` (String) - Required, identifies the source facility
- `priority` (Integer) - 1-100 (lower = higher priority)
- `isActive` (Boolean) - Replaces `active`
- `coverageType` (CoverageType enum) - ZIP_RANGE, STATE, or POLYGON
- `zipRangeStart`, `zipRangeEnd`, `zipPrefix` - For ZIP_RANGE coverage
- `state` (List<String>) - For STATE coverage
- `country` (List<String>) - For STATE coverage
- `coveragePolygon` (GeoPolygon) - For POLYGON (GeoJSON) coverage
- `location` (GeoPoint) - Facility location for geospatial queries
- `maxDistanceMiles` (Double) - Maximum distance from facility
- `lastUpdated` (LocalDateTime) - Single timestamp

### 2. TransitOption Model (`TransitOption.java`)

#### Updated Structure:
- `rank` (Integer) - Determines preference order (lower = higher priority)
- `carrier` (String) - Carrier name (FEDEX, UPS, USPS, etc.)
- `serviceLevel` (String) - Service level (GROUND, AIR, PRIORITY, etc.)
- `transitDays` (Integer) - Number of days for delivery
- `cost` (Double) - Base cost
- `isActive` (Boolean) - Active status
- `costPerMile` (Double) - Optional cost modifier
- `costPerPound` (Double) - Optional cost modifier

#### Removed Fields:
- `time` - Renamed to `transitDays`
- `method` - Renamed to `serviceLevel`
- `carrierCode` - Renamed to `carrier`

### 3. New Model Classes

#### `CoverageType.java` (Enum)
```java
- ZIP_RANGE
- STATE  
- POLYGON
```

#### `GeoPoint.java`
- MongoDB GeoJSON Point representation
- Format: `{ type: "Point", coordinates: [longitude, latitude] }`
- Enables geospatial queries

#### `GeoPolygon.java`
- MongoDB GeoJSON Polygon representation
- Format: `{ type: "Polygon", coordinates: [[[lng, lat], ...]] }`
- Supports complex geographic boundaries

### 4. Removed Model Classes
- `LocationCriteria.java` - No longer needed with explicit coverage types
- `LocationType.java` - Replaced by CoverageType
- `SelectionStrategy.java` - Transit selection now based on rank only
- `ShippingMethod.java` - Merged into TransitOption

## Service Layer Changes

### LaneRepository
- Updated queries from organization-based to facility-based
- Added methods for ZIP, state, and country matching
- Compound index updated: `facility_active_priority_idx`

### LaneService
- Simplified matching logic based on coverage types
- Added `findMatchingLanes()` for destination matching
- Transit option selection based on rank (lowest = highest priority)
- Removed idempotent save complexity

### LaneValidationService
- Updated to validate new coverage fields
- Added validation for ZIP ranges, states, and polygons
- Validates transit options with rank-based structure
- Maintains graceful degradation for external services

## Controller Changes

### LaneController
- Updated endpoints from `/organization/{org}` to `/facility/{facilityId}`
- Match and transit selection now based on destination only
- Added `/lanes/{id}/transit-options` endpoint
- Removed async/bulk processing endpoints (can be re-added if needed)

## DTOs Updated

### LaneMatchRequest
- `facilityId` (required) - Facility to match from
- `destinationZip` - Destination zip code
- `destinationState` - Destination state
- `destinationCountry` - Destination country

### TransitSelectionRequest
- Same fields as LaneMatchRequest
- Removed `strategy` field (now based on rank)

## Component Updates

### LanePersistentComponent
- Updated to use new model structure
- Simplified save logic (create or update)
- Updated logging to use facilityId

### LaneIngestComponent
- Updated entity ID extraction to use facilityId
- Removed routeName mapping

### LaneValidationComponent
- No changes needed (delegates to LaneValidationService)

### LaneEnrichComponent
- No changes needed (rule-based, works with any payload structure)

## Sample Data

Updated `sample-data/lanes.json` with 5 example lanes demonstrating:
1. ZIP_RANGE coverage (DC001, DC004)
2. STATE coverage (DC002, DC003)
3. POLYGON coverage (DC005)
4. Multiple transit options per lane
5. Optional cost modifiers (costPerMile, costPerPound)

## MongoDB Indexes

Updated indexes in Lane model:
```java
@CompoundIndex(name = "facility_active_priority_idx", 
               def = "{'facilityId': 1, 'isActive': 1, 'priority': 1}")
@GeoSpatialIndexed // on location field
```

## API Examples

### Create Lane
```bash
POST /api/v1/lanes
{
  "facilityId": "DC001",
  "priority": 1,
  "isActive": true,
  "coverageType": "ZIP_RANGE",
  "zipRangeStart": "90000",
  "zipRangeEnd": "90999",
  "transitOptions": [...]
}
```

### Find Matching Lanes
```bash
POST /api/v1/lanes/match
{
  "facilityId": "DC001",
  "destinationZip": "90210",
  "destinationState": "CA",
  "destinationCountry": "US"
}
```

### Select Best Transit
```bash
POST /api/v1/lanes/transit/select
{
  "facilityId": "DC001",
  "destinationZip": "90210"
}
```

## Verification

✅ All Java files compile without errors
✅ Model structure matches specification
✅ Repository queries updated
✅ Service layer methods updated
✅ Controller endpoints updated
✅ DTOs updated
✅ Validation logic updated
✅ Components updated
✅ Sample data updated
✅ Obsolete files removed

## Next Steps

1. **Database Migration**: Update existing lane documents in MongoDB to new structure
2. **Testing**: Create/update unit and integration tests
3. **Documentation**: Update API documentation and user guides
4. **Geospatial Queries**: Implement MongoDB geospatial queries for POLYGON coverage
5. **Performance**: Monitor query performance with new indexes

## Notes

- The new structure is more flexible and scalable
- Unlimited transit options can be embedded without schema changes
- Geographic coverage is more precise with ZIP, state, and polygon support
- Priority system (1-100) provides finer control than before
- Rank-based transit selection is simpler and more predictable
