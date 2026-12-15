package com.nitnk.FeFlagAndReConfig.repository;

import com.nitnk.FeFlagAndReConfig.entity.ProjectEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface ProjectRepository extends MongoRepository<ProjectEntity, String> {
    List<ProjectEntity> findByOrgId(String orgId);
    Page<ProjectEntity> findByOrgId(String orgId, Pageable pageable);
    ProjectEntity findByOrgIdAndSlug(String orgId, String slug);
    boolean existsByOrgIdAndSlug(String orgId, String slug);
}
