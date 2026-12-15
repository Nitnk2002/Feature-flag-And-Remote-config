package com.nitnk.FeFlagAndReConfig.repository;

import com.nitnk.FeFlagAndReConfig.entity.TeamInvitationEntity;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface TeamInvitationRepository extends MongoRepository<TeamInvitationEntity, String> {
    List<TeamInvitationEntity> findByOrgIdOrderByCreatedAtDesc(String orgId);
    TeamInvitationEntity findByTokenHash(String tokenHash);
    boolean existsByOrgIdAndEmailAndStatus(String orgId, String email, String status);
}
