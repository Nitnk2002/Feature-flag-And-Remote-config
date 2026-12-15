package com.nitnk.FeFlagAndReConfig.repository;

import com.nitnk.FeFlagAndReConfig.entity.UserEntity;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface UserRepository extends MongoRepository<UserEntity, String> {

    UserEntity findByUsername(String username);
    UserEntity findByEmail(String email);
    List<UserEntity> findByOrgId(String orgId);
    boolean existsByUsername(String username);
    boolean existsByEmail(String email);
    long countByOrgId(String orgId);
}
