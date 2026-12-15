package com.nitnk.FeFlagAndReConfig.enums;

import com.fasterxml.jackson.annotation.JsonValue;

public enum EvaluationReason {
    FLAG_NOT_FOUND("FLAG_NOT_FOUND"),
    FLAG_DISABLED("FLAG_DISABLED"),
    SCHEDULE_INACTIVE("SCHEDULE_INACTIVE"),
    PREREQUISITE_FAILED("PREREQUISITE_FAILED"),
    TARGETING_MATCH("TARGETING_MATCH"),
    PERCENTAGE_ROLLOUT("PERCENTAGE_ROLLOUT"),
    DEFAULT("DEFAULT"),
    FALLBACK("FALLBACK");

    private final String value;

    EvaluationReason(String value) {
        this.value = value;
    }

    @JsonValue
    public String getValue() {
        return value;
    }
}
