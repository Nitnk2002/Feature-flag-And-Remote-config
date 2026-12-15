package com.nitnk.FeFlagAndReConfig.dto.request;

import com.nitnk.FeFlagAndReConfig.entity.EnvValue;
import com.nitnk.FeFlagAndReConfig.enums.ConfigValueType;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class RemoteConfigUpdateRequest {
    @Size(max = 500, message = "Description must not exceed 500 characters")
    private String description;

    private ConfigValueType valueType;
    private List<EnvValue> environments;
}
