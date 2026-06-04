package com.rapid.oms.lane.service;

import com.rapid.oms.pipeline.metadata.service.FrameworkConfigurationService;
import com.rapid.oms.pipeline.metadata.model.FrameworkConfiguration;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Provides configuration-driven carrier and service level validation.
 * Reads from framework_configurations collection via pipeline's FrameworkConfigurationService
 * which already has L1 Caffeine + L2 Redis caching.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class CarrierServiceLevelConfigService {

    private final FrameworkConfigurationService frameworkConfigService;

    /**
     * Get all active carrier codes from framework configuration.
     */
    public Set<String> getActiveCarrierCodes() {
        List<FrameworkConfiguration> carriers = frameworkConfigService.getActive("CARRIER");
        return carriers.stream()
                .map(FrameworkConfiguration::getCode)
                .collect(Collectors.toSet());
    }

    /**
     * Get all active service level codes from framework configuration.
     */
    public Set<String> getActiveServiceLevelCodes() {
        List<FrameworkConfiguration> levels = frameworkConfigService.getActive("SERVICE_LEVEL");
        return levels.stream()
                .map(FrameworkConfiguration::getCode)
                .collect(Collectors.toSet());
    }

    /**
     * Check if a carrier code is valid (exists in active configuration).
     */
    public boolean isValidCarrier(String code) {
        return getActiveCarrierCodes().contains(code);
    }

    /**
     * Check if a service level code is valid (exists in active configuration).
     */
    public boolean isValidServiceLevel(String code) {
        return getActiveServiceLevelCodes().contains(code);
    }
}
