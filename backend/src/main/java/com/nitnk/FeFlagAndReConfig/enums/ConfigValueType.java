package com.nitnk.FeFlagAndReConfig.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public enum ConfigValueType {
    STRING("string"),
    BOOLEAN("boolean"),
    NUMBER("number"),
    JSON("json");

    private final String value;

    ConfigValueType(String value) {
        this.value = value;
    }

    @JsonValue
    public String getValue() {
        return value;
    }

    @JsonCreator
    public static ConfigValueType fromValue(String value) {
        for (ConfigValueType type : ConfigValueType.values()) {
            if (type.value.equalsIgnoreCase(value)) {
                return type;
            }
        }
        throw new IllegalArgumentException("Unknown enum type " + value);
    }
}
