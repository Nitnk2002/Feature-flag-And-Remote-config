package com.nitnk.FeFlagAndReConfig.services;

import com.nitnk.FeFlagAndReConfig.entity.OrganizationEntity;
import com.nitnk.FeFlagAndReConfig.repository.OrganizationRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
public class OrganizationService {

    private final OrganizationRepository organizationRepository;

    public OrganizationService(OrganizationRepository organizationRepository) {
        this.organizationRepository = organizationRepository;
    }

    public OrganizationEntity getOrgBySlug(String slug) {
        return organizationRepository.findBySlug(slug);
    }

    public OrganizationEntity getOrgById(String id) {
        return organizationRepository.findById(id).orElse(null);
    }

    public OrganizationEntity createOrganization(String name, String slug, String plan) {
        OrganizationEntity org = new OrganizationEntity();
        org.setName(name);
        org.setSlug(slug);
        org.setPlan(plan);
        org.setMemberCount(1);
        org.setCreatedAt(LocalDateTime.now());
        return organizationRepository.save(org);
    }
}
