package com.finagent.platform.file.repository;

import com.finagent.platform.file.model.FileUploadAttemptEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FileUploadAttemptRepository
        extends JpaRepository<FileUploadAttemptEntity, Long> {

    List<FileUploadAttemptEntity>
            findTop100ByOrganizationIdOrderByStartedAtDesc(Long organizationId);
}
