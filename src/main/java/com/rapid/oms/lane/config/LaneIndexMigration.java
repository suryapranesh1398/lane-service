package com.rapid.oms.lane.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

/**
 * One-time migration: drops the legacy 2d `location` index from the lanes collection.
 * 
 * Background: the field was previously annotated @GeoSpatialIndexed (2d type).
 * It is now @GeoSpatialIndexed(name="location_2dsphere", type=GEO_2DSPHERE).
 * The old index is harmless but wastes space and slows inserts.
 */
@Slf4j
@Component
public class LaneIndexMigration implements ApplicationRunner {

    private final MongoTemplate mongoTemplate;

    public LaneIndexMigration(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            mongoTemplate.indexOps("lanes").dropIndex("location");
            log.info("[LaneIndexMigration] Dropped legacy 2d index 'location' from lanes collection.");
        } catch (Exception e) {
            // Index doesn't exist or already dropped — safe to ignore
            log.debug("[LaneIndexMigration] Legacy 'location' index not present (already removed or never existed): {}", e.getMessage());
        }
    }
}
