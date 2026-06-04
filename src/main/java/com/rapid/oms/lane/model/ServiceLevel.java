package com.rapid.oms.lane.model;

import lombok.Getter;

/**
 * ServiceLevel enum representing shipping service levels.
 */
@Getter
public enum ServiceLevel {
    GRND("Ground", 1, "Standard ground shipping"),
    ONE_DAY("1DAY", 2, "Next day delivery"),
    TWO_DAY("2DAY", 3, "Two day delivery"),
    THREE_DAY("3DAY", 4, "Three day delivery"),
    NDAY("NDAY", 5, "Economy/slowest transit"),
    SAME_DAY("SAME", 6, "Same day delivery"),
    OVERNIGHT("OVNT", 7, "Overnight delivery"),
    EXPRESS("EXPR", 8, "Express delivery"),
    PRIORITY("PRIO", 9, "Priority delivery"),
    FREIGHT("FRGT", 10, "Freight/LTL shipping");

    private final String code;
    private final int priority;
    private final String description;

    ServiceLevel(String code, int priority, String description) {
        this.code = code;
        this.priority = priority;
        this.description = description;
    }

    /**
     * Find service level by code
     * @deprecated Use CarrierServiceLevelConfigService for config-driven validation
     */
    @Deprecated
    public static ServiceLevel fromCode(String code) {
        if (code == null) return null;
        for (ServiceLevel level : values()) {
            if (level.code.equalsIgnoreCase(code) || level.name().equalsIgnoreCase(code)) {
                return level;
            }
        }
        return null;
    }

    /**
     * Check if a service level code is valid
     * @deprecated Use CarrierServiceLevelConfigService.isValidServiceLevel() for config-driven validation
     */
    @Deprecated
    public static boolean isValid(String code) {
        return fromCode(code) != null;
    }

    /**
     * Get allowed codes as comma-separated string
     * @deprecated Use CarrierServiceLevelConfigService.getActiveServiceLevelCodes() instead
     */
    @Deprecated
    public static String getAllowedCodes() {
        StringBuilder sb = new StringBuilder();
        for (ServiceLevel level : values()) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(level.code);
        }
        return sb.toString();
    }
}
