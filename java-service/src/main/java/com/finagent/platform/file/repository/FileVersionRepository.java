package com.finagent.platform.file.repository;

import com.finagent.platform.file.model.FileVersionEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FileVersionRepository
        extends JpaRepository<FileVersionEntity, Long> {

    boolean existsByFileIdAndSha256(Long fileId, String sha256);

    List<FileVersionEntity> findAllByFileIdOrderByVersionNumberDesc(
            Long fileId);

    Optional<FileVersionEntity> findByFileIdAndVersionNumber(
            Long fileId,
            int versionNumber);
}
