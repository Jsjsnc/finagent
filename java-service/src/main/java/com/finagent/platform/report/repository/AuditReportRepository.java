package com.finagent.platform.report.repository;

import com.finagent.platform.report.model.AuditReportEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuditReportRepository extends JpaRepository<AuditReportEntity, Long> {

    @Query("select coalesce(max(r.versionNumber), 0) from AuditReportEntity r where r.task.id = :taskId")
    int findMaxVersionByTaskId(@Param("taskId") Long taskId);

    @EntityGraph(attributePaths = {"task", "task.organization"})
    Optional<AuditReportEntity> findFirstByTaskIdOrderByVersionNumberDesc(Long taskId);

    @EntityGraph(attributePaths = {"task", "task.organization"})
    List<AuditReportEntity> findAllByTaskOrganizationIdOrderByCreatedAtDesc(
            Long organizationId,
            Pageable pageable);

    @EntityGraph(attributePaths = {"task", "task.organization"})
    List<AuditReportEntity> findAllByTaskOrganizationIdAndTaskIdNotOrderByCreatedAtDesc(
            Long organizationId,
            Long taskId,
            Pageable pageable);
}
