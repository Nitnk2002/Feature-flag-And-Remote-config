package com.nitnk.FeFlagAndReConfig.dto.request;

import com.nitnk.FeFlagAndReConfig.entity.EnvironmentConfig;
import com.nitnk.FeFlagAndReConfig.enums.FlagType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class FeatureFlagUpdateRequest {
    @Size(min = 1, max = 150, message = "Flag name must be between 1 and 150 characters")
    private String name;

    @Size(max = 500, message = "Description must not exceed 500 characters")
    private String description;

    private FlagType type;
    private List<String> tags;

    @Valid
    private List<EnvironmentConfig> environments;
}
