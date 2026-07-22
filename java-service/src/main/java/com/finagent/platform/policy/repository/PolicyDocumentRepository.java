package com.finagent.platform.policy.repository;

import com.finagent.platform.policy.model.PolicyDocumentEntity;
import com.finagent.platform.policy.model.PolicyStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PolicyDocumentRepository
        extends JpaRepository<PolicyDocumentEntity, Long> {

    List<PolicyDocumentEntity> findAllByOrganizationIdOrderByUpdatedAtDesc(
            Long organizationId);

    List<PolicyDocumentEntity> findAllByOrganizationIdAndStatusOrderByUpdatedAtDesc(
            Long organizationId,
            PolicyStatus status);

    Optional<PolicyDocumentEntity> findByIdAndOrganizationId(
            Long id,
            Long organizationId);

    boolean existsByOrganizationIdAndPolicyCode(
            Long organizationId,
            String policyCode);
}
