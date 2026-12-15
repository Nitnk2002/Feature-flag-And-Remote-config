package com.nitnk.FeFlagAndReConfig.dto.request;

import com.nitnk.FeFlagAndReConfig.entity.EnvValue;
import com.nitnk.FeFlagAndReConfig.enums.ConfigValueType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class RemoteConfigCreateRequest {
    @NotBlank(message = "Config key is required")
    @Size(max = 100, message = "Config key must not exceed 100 characters")
    @Pattern(regexp = "^[a-zA-Z0-9._-]+$", message = "Config key may only contain letters, numbers, dots, underscores, and hyphens")
    private String key;

    @Size(max = 500, message = "Description must not exceed 500 characters")
    private String description;

    @NotNull(message = "Value type is required")
    private ConfigValueType valueType;

    private List<EnvValue> environments;
}
