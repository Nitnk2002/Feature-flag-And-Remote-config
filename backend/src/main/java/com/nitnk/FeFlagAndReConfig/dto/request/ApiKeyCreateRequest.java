package com.nitnk.FeFlagAndReConfig.dto.request;

import com.nitnk.FeFlagAndReConfig.enums.Environment;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ApiKeyCreateRequest {
    @NotBlank(message = "API key name is required")
    @Size(max = 100, message = "API key name must not exceed 100 characters")
    private String name;

    @NotNull(message = "Environment is required")
    private Environment environment;

    @NotBlank(message = "API key type is required")
    @Pattern(regexp = "^(client|server)$", message = "API key type must be 'client' or 'server'")
    private String type;
}
