package com.nitnk.FeFlagAndReConfig.dto.request;

import com.nitnk.FeFlagAndReConfig.entity.EnvironmentConfig;
import com.nitnk.FeFlagAndReConfig.enums.FlagType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class FeatureFlagCreateRequest {
    @NotBlank(message = "Flag key is required")
    @Size(max = 100, message = "Flag key must not exceed 100 characters")
    @Pattern(regexp = "^[a-zA-Z0-9._-]+$", message = "Flag key may only contain letters, numbers, dots, underscores, and hyphens")
    private String key;

    @NotBlank(message = "Flag name is required")
    @Size(max = 150, message = "Flag name must not exceed 150 characters")
    private String name;

    @Size(max = 500, message = "Description must not exceed 500 characters")
    private String description;

    @NotNull(message = "Flag type is required")
    private FlagType type;

    private List<String> tags;

    @Valid
    private List<EnvironmentConfig> environments;
}
