package com.finagent.platform.audit.repository;

import com.finagent.platform.audit.model.TaskStateHistoryEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TaskStateHistoryRepository
        extends JpaRepository<TaskStateHistoryEntity, Long> {

    List<TaskStateHistoryEntity>
            findAllByTaskIdOrderByCreatedAtAscIdAsc(Long taskId);
}
