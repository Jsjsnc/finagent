package com.finagent.platform.integration.repository;

import com.finagent.platform.integration.model.InboxMessageEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InboxMessageRepository
        extends JpaRepository<InboxMessageEntity, String> {
}
