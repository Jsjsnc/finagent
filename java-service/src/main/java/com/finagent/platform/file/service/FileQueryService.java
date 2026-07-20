package com.finagent.platform.file.service;

import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.file.api.FileDetailResponse;
import com.finagent.platform.file.api.FileSummaryResponse;
import com.finagent.platform.file.api.FileVersionResponse;
import com.finagent.platform.file.model.FileVersionEntity;
import com.finagent.platform.file.model.FinancialFileEntity;
import com.finagent.platform.file.repository.FileVersionRepository;
import com.finagent.platform.file.repository.FinancialFileRepository;
import com.finagent.platform.file.storage.FileStorage;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class FileQueryService {

    private final FinancialFileRepository fileRepository;
    private final FileVersionRepository versionRepository;
    private final FileStorage storage;

    public FileQueryService(
            FinancialFileRepository fileRepository,
            FileVersionRepository versionRepository,
            FileStorage storage) {
        this.fileRepository = fileRepository;
        this.versionRepository = versionRepository;
        this.storage = storage;
    }

    public List<FileSummaryResponse> listFiles(AuthenticatedActor actor) {
        return fileRepository
                .findAllByOrganizationIdOrderByCreatedAtDesc(
                        actor.organizationId())
                .stream()
                .map(FileSummaryResponse::from)
                .toList();
    }

    public FileDetailResponse getFile(
            AuthenticatedActor actor,
            Long fileId) {
        FinancialFileEntity file = findFile(actor, fileId);
        List<FileVersionResponse> versions = versionRepository
                .findAllByFileIdOrderByVersionNumberDesc(fileId)
                .stream()
                .map(FileVersionResponse::from)
                .toList();
        return new FileDetailResponse(
                FileSummaryResponse.from(file),
                versions);
    }

    public FileDownload download(
            AuthenticatedActor actor,
            Long fileId,
            int versionNumber) {
        findFile(actor, fileId);
        FileVersionEntity version = versionRepository
                .findByFileIdAndVersionNumber(fileId, versionNumber)
                .orElseThrow(() -> new FileOperationException(
                        "FILE_VERSION_NOT_FOUND",
                        HttpStatus.NOT_FOUND,
                        "文件版本不存在：v" + versionNumber));
        return new FileDownload(
                version.getOriginalName(),
                version.getContentType(),
                version.getSizeBytes(),
                storage.load(version.getStorageKey()));
    }

    private FinancialFileEntity findFile(
            AuthenticatedActor actor,
            Long fileId) {
        return fileRepository
                .findByIdAndOrganizationId(
                        fileId,
                        actor.organizationId())
                .orElseThrow(() -> new FileOperationException(
                        "FINANCIAL_FILE_NOT_FOUND",
                        HttpStatus.NOT_FOUND,
                        "财务文件不存在：" + fileId));
    }
}
