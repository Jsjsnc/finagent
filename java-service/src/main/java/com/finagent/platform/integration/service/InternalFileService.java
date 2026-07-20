package com.finagent.platform.integration.service;

import com.finagent.platform.file.model.FileVersionEntity;
import com.finagent.platform.file.repository.FileVersionRepository;
import com.finagent.platform.file.service.FileDownload;
import com.finagent.platform.file.storage.FileStorage;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class InternalFileService {

    private final FileVersionRepository versionRepository;
    private final FileStorage storage;

    public InternalFileService(
            FileVersionRepository versionRepository,
            FileStorage storage) {
        this.versionRepository = versionRepository;
        this.storage = storage;
    }

    public FileDownload download(Long fileVersionId) {
        FileVersionEntity version = versionRepository.findById(fileVersionId)
                .orElseThrow(() -> new IntegrationException(
                        "FILE_VERSION_NOT_FOUND",
                        HttpStatus.NOT_FOUND,
                        "文件版本不存在：" + fileVersionId));
        return new FileDownload(
                version.getOriginalName(),
                version.getContentType(),
                version.getSizeBytes(),
                storage.load(version.getStorageKey()));
    }

    public String sha256(Long fileVersionId) {
        return versionRepository.findById(fileVersionId)
                .map(FileVersionEntity::getSha256)
                .orElseThrow(() -> new IntegrationException(
                        "FILE_VERSION_NOT_FOUND",
                        HttpStatus.NOT_FOUND,
                        "文件版本不存在：" + fileVersionId));
    }
}
