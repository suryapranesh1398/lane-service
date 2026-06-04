package com.rapid.oms.lane.model;

import lombok.Getter;

/**
 * Carrier enum representing available shipping carriers.
 */
@Getter
public enum Carrier {
    FEDEX("FedEx", "FEDEX"),
    UPS("United Parcel Service", "UPS"),
    USPS("United States Postal Service", "USPS"),
    DHL("DHL Express", "DHL"),
    ONTRAC("OnTrac", "ONTRAC"),
    LASERSHIP("LaserShip", "LASERSHIP"),
    LSO("Lone Star Overnight", "LSO"),
    SPEEE("Spee-Dee Delivery", "SPEEE"),
    GSO("Golden State Overnight", "GSO"),
    AMAZON("Amazon Logistics", "AMZL"),
    VEHO("Veho", "VEHO"),
    SAIA("Saia LTL Freight", "SAIA"),
    XPOL("XPO Logistics", "XPOL"),
    RLCA("R+L Carriers", "RLCA"),
    ESTF("Estes Express", "ESTF"),
    ABFL("ABF Freight", "ABFL"),
    YRCW("Yellow Freight", "YRCW"),
    ODFL("Old Dominion", "ODFL"),
    COURIER("Local Courier", "COUR"),
    CUSTOM("Custom Carrier", "CUST");

    private final String displayName;
    private final String code;

    Carrier(String displayName, String code) {
        this.displayName = displayName;
        this.code = code;
    }

    /**
     * Find carrier by code
     * @deprecated Use CarrierServiceLevelConfigService for config-driven validation
     */
    @Deprecated
    public static Carrier fromCode(String code) {
        if (code == null) return null;
        for (Carrier carrier : values()) {
            if (carrier.code.equalsIgnoreCase(code) || carrier.name().equalsIgnoreCase(code)) {
                return carrier;
            }
        }
        return null;
    }

    /**
     * Check if a carrier code is valid
     * @deprecated Use CarrierServiceLevelConfigService.isValidCarrier() for config-driven validation
     */
    @Deprecated
    public static boolean isValid(String code) {
        return fromCode(code) != null;
    }
}
