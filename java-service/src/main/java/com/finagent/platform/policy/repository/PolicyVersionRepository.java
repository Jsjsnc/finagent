package com.finagent.platform.policy.repository;

import com.finagent.platform.policy.model.PolicyVersionEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PolicyVersionRepository
        extends JpaRepository<PolicyVersionEntity, Long> {

    List<PolicyVersionEntity> findAllByDocumentIdOrderByVersionNumberDesc(Long documentId);

    Optional<PolicyVersionEntity> findByDocumentIdAndVersionNumber(
            Long documentId,
            int versionNumber);
}
