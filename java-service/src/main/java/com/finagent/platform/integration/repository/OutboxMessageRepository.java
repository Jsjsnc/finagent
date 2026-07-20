package com.finagent.platform.integration.repository;

import com.finagent.platform.integration.model.OutboxMessageEntity;
import com.finagent.platform.integration.model.OutboxStatus;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OutboxMessageRepository
        extends JpaRepository<OutboxMessageEntity, Long> {

    List<OutboxMessageEntity>
            findTop50ByStatusAndNextAttemptAtLessThanEqualOrderByCreatedAtAsc(
                    OutboxStatus status,
                    Instant nextAttemptAt);
}
