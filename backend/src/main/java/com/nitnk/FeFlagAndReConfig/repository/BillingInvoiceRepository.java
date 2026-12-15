package com.nitnk.FeFlagAndReConfig.repository;

import com.nitnk.FeFlagAndReConfig.entity.BillingInvoiceEntity;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface BillingInvoiceRepository extends MongoRepository<BillingInvoiceEntity, String> {
    List<BillingInvoiceEntity> findByOrgIdOrderByCreatedAtDesc(String orgId);
}
