package com.nitnk.FeFlagAndReConfig.services;

import com.nitnk.FeFlagAndReConfig.entity.SegmentEntity;
import com.nitnk.FeFlagAndReConfig.entity.TargetingRule;
import com.nitnk.FeFlagAndReConfig.exception.DuplicateResourceException;
import com.nitnk.FeFlagAndReConfig.exception.ResourceNotFoundException;
import com.nitnk.FeFlagAndReConfig.repository.SegmentRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class SegmentService {

    private final SegmentRepository segmentRepository;

    public SegmentService(SegmentRepository segmentRepository) {
        this.segmentRepository = segmentRepository;
    }

    public List<SegmentEntity> listSegments(String projectId) {
        return segmentRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
    }

    public Optional<SegmentEntity> findByProjectIdAndKey(String projectId, String key) {
        if (projectId == null || key == null || key.isBlank()) {
            return Optional.empty();
        }
        return segmentRepository.findByProjectIdAndKey(projectId, key.trim());
    }

    public SegmentEntity createSegment(
            String projectId,
            String key,
            String name,
            String description,
            List<String> includedUserIds,
            List<TargetingRule> rules,
            String actor) {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("Segment key is required");
        }
        String normalizedKey = key.trim().toLowerCase();
        if (segmentRepository.existsByProjectIdAndKey(projectId, normalizedKey)) {
            throw new DuplicateResourceException("Segment already exists: " + normalizedKey);
        }
        SegmentEntity seg = new SegmentEntity();
        seg.setProjectId(projectId);
        seg.setKey(normalizedKey);
        seg.setName(name != null && !name.isBlank() ? name.trim() : normalizedKey);
        seg.setDescription(description);
        seg.setIncludedUserIds(includedUserIds);
        seg.setRules(rules);
        seg.setCreatedBy(actor);
        seg.setUpdatedBy(actor);
        seg.setCreatedAt(LocalDateTime.now());
        seg.setUpdatedAt(LocalDateTime.now());
        return segmentRepository.save(seg);
    }

    public SegmentEntity updateSegment(
            String projectId,
            String key,
            String name,
            String description,
            List<String> includedUserIds,
            List<TargetingRule> rules,
            String actor) {
        SegmentEntity existing = segmentRepository.findByProjectIdAndKey(projectId, key.trim().toLowerCase())
                .orElseThrow(() -> new ResourceNotFoundException("Segment not found: " + key));
        if (name != null) existing.setName(name.trim());
        if (description != null) existing.setDescription(description);
        if (includedUserIds != null) existing.setIncludedUserIds(includedUserIds);
        if (rules != null) existing.setRules(rules);
        existing.setUpdatedBy(actor);
        existing.setUpdatedAt(LocalDateTime.now());
        return segmentRepository.save(existing);
    }

    public void deleteSegment(String projectId, String key) {
        SegmentEntity existing = segmentRepository.findByProjectIdAndKey(projectId, key.trim().toLowerCase())
                .orElseThrow(() -> new ResourceNotFoundException("Segment not found: " + key));
        segmentRepository.delete(existing);
    }
}
