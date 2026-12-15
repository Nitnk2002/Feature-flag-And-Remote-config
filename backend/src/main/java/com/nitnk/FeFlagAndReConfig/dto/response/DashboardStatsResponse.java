package com.nitnk.FeFlagAndReConfig.dto.response;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class DashboardStatsResponse {
    private long totalFlags;
    private long activeFlags;
    private long totalConfigs;
    private long evaluationsToday;
    private long connectedSdks;
    private long teamMembers;
}
