package com.nitnk.FeFlagAndReConfig.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public enum AuditAction {
    FLAG_CREATED("flag_created"),
    FLAG_UPDATED("flag_updated"),
    FLAG_ENABLED("flag_enabled"),
    FLAG_DISABLED("flag_disabled"),
    FLAG_DELETED("flag_deleted"),
    FLAG_ARCHIVED("flag_archived"),
    CONFIG_CREATED("config_created"),
    CONFIG_UPDATED("config_updated"),
    CONFIG_DELETED("config_deleted"),
    API_KEY_CREATED("api_key_created"),
    API_KEY_REVOKED("api_key_revoked"),
    MEMBER_INVITED("member_invited"),
    MEMBER_REMOVED("member_removed");

    private final String value;

    AuditAction(String value) {
        this.value = value;
    }

    @JsonValue
    public String getValue() {
        return value;
    }

    @JsonCreator
    public static AuditAction fromValue(String value) {
        for (AuditAction action : AuditAction.values()) {
            if (action.value.equalsIgnoreCase(value)) {
                return action;
            }
        }
        throw new IllegalArgumentException("Unknown enum type " + value);
    }
}
