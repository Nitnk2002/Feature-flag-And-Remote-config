package com.nitnk.FeFlagAndReConfig.entity;

import com.nitnk.FeFlagAndReConfig.enums.UserRole;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

@Document(collection = "team_invitations")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class TeamInvitationEntity {
    @Id
    private String id;

    @Indexed
    private String orgId;

    private String email;
    private UserRole role;
    private String invitedBy;

    @Indexed(unique = true)
    private String tokenHash;

    private String status; // "PENDING", "ACCEPTED", "REVOKED"
    private LocalDateTime expiresAt;

    @CreatedDate
    private LocalDateTime createdAt;
}
