# Lane Service

A microservice for managing warehouse lanes in the Cloud OMS system.

## Technology Stack

- **Framework**: Spring Boot 3.2.0
- **Language**: Java 17
- **Database**: MongoDB
- **Build Tool**: Maven
- **Dependencies**: common-lib (shared library)

## Features

- Create, read, update, and delete lanes
- Query lanes by warehouse, zone, status, and type
- Support for different lane types (PICKING, PACKING, STORAGE, RECEIVING, SHIPPING, CROSS_DOCK, STAGING)
- Lane status management (ACTIVE, INACTIVE, MAINTENANCE, FULL)
- RESTful API endpoints
- MongoDB persistence
- Actuator endpoints for health and metrics
- Prometheus metrics integration

## Prerequisites

- Java 17 or higher
- Maven 3.6+
- MongoDB instance running on localhost:27017
- common-lib installed in local Maven repository

## Building the Project

```bash
mvn clean install
```

## Running the Application

```bash
mvn spring-boot:run
```

The service will start on port 8082.

## API Endpoints

### Create Lane
```
POST /api/lanes
Content-Type: application/json

{
  "name": "Lane A1",
  "description": "Picking lane in zone A",
  "type": "PICKING",
  "warehouseId": "WH001",
  "zoneId": "ZONE-A",
  "status": "ACTIVE",
  "capacity": 100
}
```

### Get Lane by ID
```
GET /api/lanes/{id}
```

### Get All Lanes
```
GET /api/lanes
```

### Get Lanes by Warehouse
```
GET /api/lanes/warehouse/{warehouseId}
```

### Get Lanes by Zone
```
GET /api/lanes/zone/{zoneId}
```

### Get Lanes by Status
```
GET /api/lanes/status/{status}
```

### Get Lanes by Type
```
GET /api/lanes/type/{type}
```

### Get Active Lanes by Warehouse
```
GET /api/lanes/warehouse/{warehouseId}/active
```

### Update Lane
```
PUT /api/lanes/{id}
Content-Type: application/json

{
  "name": "Updated Lane Name",
  "status": "MAINTENANCE"
}
```

### Delete Lane
```
DELETE /api/lanes/{id}
```

## Configuration

Application properties can be configured in `src/main/resources/application.properties`:

- `spring.data.mongodb.uri`: MongoDB connection string
- `server.port`: Server port (default: 8082)
- `logging.level.com.rapid.oms.lane`: Logging level for the service

## Health Check

```
GET http://localhost:8082/actuator/health
```

## Metrics

```
GET http://localhost:8082/actuator/prometheus
```

## Project Structure

```
lane-service/
├── src/
│   ├── main/
│   │   ├── java/
│   │   │   └── com/rapid/oms/lane/
│   │   │       ├── controller/
│   │   │       │   └── LaneController.java
│   │   │       ├── model/
│   │   │       │   ├── Lane.java
│   │   │       │   ├── LaneStatus.java
│   │   │       │   └── LaneType.java
│   │   │       ├── repository/
│   │   │       │   └── LaneRepository.java
│   │   │       ├── service/
│   │   │       │   └── LaneService.java
│   │   │       └── LaneServiceApplication.java
│   │   └── resources/
│   │       └── application.properties
│   └── test/
│       └── java/
│           └── com/rapid/oms/lane/
│               └── LaneServiceApplicationTests.java
└── pom.xml
```

## Dependencies

This service depends on:
- common-lib (com.rapid.oms.common:common-lib:1.0-SNAPSHOT)

Make sure to build and install the common-lib in your local Maven repository before building this service.
