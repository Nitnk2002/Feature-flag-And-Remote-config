package com.nitnk.FeFlagAndReConfig.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class GitHubCallbackRequest {
    @NotBlank(message = "Authorization code is required")
    private String code;
}
