package com.finagent.platform.integration.repository;

import com.finagent.platform.integration.model.AgentExecutionEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AgentExecutionRepository
        extends JpaRepository<AgentExecutionEntity, Long> {

    @EntityGraph(attributePaths = {
            "task",
            "task.organization",
            "task.fileVersion",
            "task.fileVersion.file"
    })
    Optional<AgentExecutionEntity> findByTaskId(Long taskId);

    @EntityGraph(attributePaths = {
            "task",
            "task.organization",
            "task.fileVersion",
            "task.fileVersion.file"
    })
    Optional<AgentExecutionEntity> findByRequestMessageId(
            String requestMessageId);
}
