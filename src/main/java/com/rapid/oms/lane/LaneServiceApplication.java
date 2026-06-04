package com.rapid.oms.lane;

import com.rapid.oms.pipeline.PipelineFrameworkApplication;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.data.mongodb.config.EnableMongoAuditing;
import org.springframework.data.mongodb.repository.config.EnableMongoRepositories;

@SpringBootApplication
@ComponentScan(basePackages = {
    "com.rapid.oms.lane",
    "com.rapid.oms.common",
    "com.rapid.oms.pipeline"
}, excludeFilters = @ComponentScan.Filter(
    type = FilterType.ASSIGNABLE_TYPE,
    classes = PipelineFrameworkApplication.class
))
@EnableMongoRepositories(basePackages = {
    "com.rapid.oms.lane.repository",
     "com.rapid.oms.pipeline.metadata.repository",
    "com.rapid.oms.pipeline.repository",
    "com.rapid.oms.common.repository"
})
@EnableMongoAuditing
public class LaneServiceApplication {
    
    public static void main(String[] args) {
        SpringApplication.run(LaneServiceApplication.class, args);
    }
}
