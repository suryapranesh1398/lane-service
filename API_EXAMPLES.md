# Lane Service API Examples

## 1. Create a Lane

```bash
curl -X POST http://localhost:8082/api/lanes \
  -H "Content-Type: application/json" \
  -d '{
    "organization": "AMZN-US",
    "routeName": "DC- ALL US",
    "priority": 1,
    "catchAll": true,
    "originCriteria": {
      "type": "FACILITY_TYPE",
      "values": ["DC"]
    },
    "destinationCriteria": {
      "type": "COUNTRY",
      "values": ["US"]
    },
    "active": true,
    "transitOptions": [
      {
        "time": 10,
        "method": "GRND",
        "carrierCode": "FEDG",
        "cost": 7.99,
        "rank": 1
      },
      {
        "time": 12,
        "method": "GRND",
        "carrierCode": "UPS",
        "cost": 6.99,
        "rank": 2
      }
    ]
  }'
```

## 2. Find Matching Lanes

Find lanes that match from a DC facility to California, US:

```bash
curl -X POST http://localhost:8082/api/lanes/match \
  -H "Content-Type: application/json" \
  -d '{
    "organization": "AMZN-US",
    "originType": "FACILITY_TYPE",
    "originValue": "DC",
    "originCountry": "US",
    "destinationType": "STATE",
    "destinationValue": "CA",
    "destinationCountry": "US"
  }'
```

## 3. Select Best Transit Option

### By Cost (Cheapest)

```bash
curl -X POST http://localhost:8082/api/lanes/transit/select \
  -H "Content-Type: application/json" \
  -d '{
    "organization": "AMZN-US",
    "originType": "FACILITY_TYPE",
    "originValue": "DC",
    "originCountry": "US",
    "destinationType": "COUNTRY",
    "destinationValue": "US",
    "destinationCountry": "US",
    "strategy": "CHEAPEST"
  }'
```

### By Speed (Fastest)

```bash
curl -X POST http://localhost:8082/api/lanes/transit/select \
  -H "Content-Type: application/json" \
  -d '{
    "organization": "AMZN-US",
    "originType": "FACILITY_TYPE",
    "originValue": "Store",
    "originCountry": "US",
    "destinationType": "STATE",
    "destinationValue": "FL",
    "destinationCountry": "US",
    "strategy": "FASTEST"
  }'
```

### By Preference (Rank)

```bash
curl -X POST http://localhost:8082/api/lanes/transit/select \
  -H "Content-Type: application/json" \
  -d '{
    "organization": "AMZN-US",
    "originType": "FACILITY_ID",
    "originValue": "ABC",
    "originCountry": "US",
    "destinationType": "STATE",
    "destinationValue": "GA",
    "destinationCountry": "US",
    "strategy": "PREFERRED"
  }'
```

## 4. Get All Lanes for an Organization

```bash
curl http://localhost:8082/api/lanes?organization=AMZN-US
```

## 5. Get Active Lanes Only

```bash
curl http://localhost:8082/api/lanes/organization/AMZN-US/active
```

## 6. Search Lanes by Name

```bash
curl http://localhost:8082/api/lanes/search?routeName=SOUTH
```

## 7. Update a Lane

```bash
curl -X PUT http://localhost:8082/api/lanes/{laneId} \
  -H "Content-Type: application/json" \
  -d '{
    "active": false,
    "priority": 10
  }'
```

## 8. Delete a Lane

```bash
curl -X DELETE http://localhost:8082/api/lanes/{laneId}
```

## Use Case Examples

### Scenario 1: Order Allocation - Find Best Carrier

When allocating an order from a DC to a customer in Florida:

1. **Call Lane Match API** to find all applicable lanes
2. **Call Transit Selection API** with strategy:
   - `CHEAPEST` - for economy shipping
   - `FASTEST` - for express shipping
   - `PREFERRED` - use carrier preference ranking

### Scenario 2: Route Configuration

Priority determines which lane is selected:
- Priority 1 (highest): DC to specific states
- Priority 2: DC to all US
- Priority 3: Store to specific states
- Priority 4+: Catch-all routes

### Scenario 3: Postal Code Range

For zip code-based routing:

```json
{
  "destinationCriteria": {
    "type": "POSTAL_CODE",
    "postalCodeStart": "30000",
    "postalCodeEnd": "39999",
    "country": "US"
  }
}
```

This matches all zip codes from 30000-39999 (Georgia area).

## Selection Strategy Guide

| Strategy | Use Case | Sorts By |
|----------|----------|----------|
| `CHEAPEST` | Cost optimization, Economy shipping | Lowest cost first |
| `FASTEST` | Express delivery, Time-sensitive orders | Shortest transit time |
| `PREFERRED` | Carrier contracts, SLA compliance | Rank (1=highest priority) |
