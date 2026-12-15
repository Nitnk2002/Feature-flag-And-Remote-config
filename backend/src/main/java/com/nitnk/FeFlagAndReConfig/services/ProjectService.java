package com.nitnk.FeFlagAndReConfig.services;

import com.nitnk.FeFlagAndReConfig.entity.ProjectEntity;
import com.nitnk.FeFlagAndReConfig.enums.Environment;
import com.nitnk.FeFlagAndReConfig.exception.DuplicateResourceException;
import com.nitnk.FeFlagAndReConfig.exception.ResourceNotFoundException;
import com.nitnk.FeFlagAndReConfig.repository.ProjectRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

@Service
public class ProjectService {

    private final ProjectRepository projectRepository;

    public ProjectService(ProjectRepository projectRepository) {
        this.projectRepository = projectRepository;
    }

    public List<ProjectEntity> getProjectsByOrgId(String orgId) {
        return projectRepository.findByOrgId(orgId);
    }

    public Page<ProjectEntity> getProjectsByOrgId(String orgId, Pageable pageable) {
        return projectRepository.findByOrgId(orgId, pageable);
    }

    public ProjectEntity createProject(String orgId, String name, String slug, String description) {
        if (projectRepository.existsByOrgIdAndSlug(orgId, slug)) {
            throw new DuplicateResourceException("Project with slug '" + slug + "' already exists in this organization");
        }
        ProjectEntity project = new ProjectEntity();
        project.setOrgId(orgId);
        project.setName(name);
        project.setSlug(slug);
        project.setDescription(description);
        project.setEnvironments(Arrays.asList(Environment.DEVELOPMENT, Environment.STAGING, Environment.PRODUCTION));
        project.setFlagCount(0);
        project.setConfigCount(0);
        project.setCreatedAt(LocalDateTime.now());
        return projectRepository.save(project);
    }

    public ProjectEntity getProjectById(String projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
    }

    public ProjectEntity updateProject(String projectId, String name, String description) {
        ProjectEntity existing = getProjectById(projectId);
        if (name != null && !name.isBlank()) {
            existing.setName(name.trim());
        }
        if (description != null) {
            existing.setDescription(description.trim());
        }
        return projectRepository.save(existing);
    }

    public void deleteProject(String projectId) {
        ProjectEntity existing = getProjectById(projectId);
        projectRepository.delete(existing);
    }
}
