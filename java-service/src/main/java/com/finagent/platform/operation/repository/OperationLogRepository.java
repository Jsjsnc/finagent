package com.finagent.platform.operation.repository;

import com.finagent.platform.operation.model.OperationLogEntity;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OperationLogRepository
        extends JpaRepository<OperationLogEntity, Long> {

    @EntityGraph(attributePaths = {"user"})
    List<OperationLogEntity>
            findTop100ByOrganizationIdOrderByCreatedAtDesc(Long organizationId);
}
