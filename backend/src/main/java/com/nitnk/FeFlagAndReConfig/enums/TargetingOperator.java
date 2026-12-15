package com.nitnk.FeFlagAndReConfig.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public enum TargetingOperator {
    EQUALS("EQUALS"),
    NOT_EQUALS("NOT_EQUALS"),
    IN("IN"),
    NOT_IN("NOT_IN"),
    EXISTS("EXISTS"),
    NOT_EXISTS("NOT_EXISTS");

    private final String value;

    TargetingOperator(String value) {
        this.value = value;
    }

    @JsonValue
    public String getValue() {
        return value;
    }

    @JsonCreator
    public static TargetingOperator fromValue(String value) {
        if (value == null) {
            throw new IllegalArgumentException("Targeting operator must not be null");
        }
        for (TargetingOperator op : TargetingOperator.values()) {
            if (op.value.equalsIgnoreCase(value.trim())) {
                return op;
            }
        }
        throw new IllegalArgumentException("Unsupported targeting operator: " + value);
    }
}
