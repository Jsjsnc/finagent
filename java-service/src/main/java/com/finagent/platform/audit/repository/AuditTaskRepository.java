package com.finagent.platform.audit.repository;

import com.finagent.platform.audit.model.AuditTaskEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditTaskRepository
        extends JpaRepository<AuditTaskEntity, Long> {

    @EntityGraph(attributePaths = {
            "fileVersion",
            "fileVersion.file",
            "createdBy"
    })
    List<AuditTaskEntity>
            findAllByOrganizationIdOrderByCreatedAtDesc(Long organizationId);

    @EntityGraph(attributePaths = {
            "fileVersion",
            "fileVersion.file",
            "createdBy"
    })
    Optional<AuditTaskEntity> findByIdAndOrganizationId(
            Long id,
            Long organizationId);
}
