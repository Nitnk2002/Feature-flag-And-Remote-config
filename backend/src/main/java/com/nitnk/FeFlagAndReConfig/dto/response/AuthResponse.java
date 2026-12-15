package com.nitnk.FeFlagAndReConfig.dto.response;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class AuthResponse {
    private String token;
    private String userId;
    private String username;
    private String name;
    private String orgId;
    private String orgSlug;
    private String projectId;
    private String projectSlug;
}
