package com.finagent.platform.file.service;

import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.file.api.FileUploadResponse;
import com.finagent.platform.file.storage.FileStorage;
import com.finagent.platform.file.storage.StoredFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class FileUploadService {

    private static final Logger log =
            LoggerFactory.getLogger(FileUploadService.class);

    private final FileUploadValidator validator;
    private final FileStorage storage;
    private final FileMetadataService metadataService;
    private final FileUploadAttemptService attemptService;

    public FileUploadService(
            FileUploadValidator validator,
            FileStorage storage,
            FileMetadataService metadataService,
            FileUploadAttemptService attemptService) {
        this.validator = validator;
        this.storage = storage;
        this.metadataService = metadataService;
        this.attemptService = attemptService;
    }

    public FileUploadResponse createFile(
            AuthenticatedActor actor,
            MultipartFile multipartFile) {
        return upload(actor, null, multipartFile);
    }

    public FileUploadResponse addVersion(
            AuthenticatedActor actor,
            Long fileId,
            MultipartFile multipartFile) {
        return upload(actor, fileId, multipartFile);
    }

    private FileUploadResponse upload(
            AuthenticatedActor actor,
            Long requestedFileId,
            MultipartFile multipartFile) {
        Long attemptId = attemptService.start(
                actor,
                requestedFileId,
                validator.safeAttemptName(multipartFile),
                validator.safeAttemptContentType(multipartFile),
                multipartFile == null ? 0 : multipartFile.getSize());

        StoredFile storedFile = null;
        try {
            UploadFileMetadata metadata = validator.validate(multipartFile);
            storedFile = storage.store(
                    actor.organizationId(),
                    multipartFile,
                    metadata.extension());

            PersistedFileVersion persisted = requestedFileId == null
                    ? metadataService.createFile(actor, metadata, storedFile)
                    : metadataService.addVersion(
                            actor,
                            requestedFileId,
                            metadata,
                            storedFile);

            markSucceeded(attemptId, persisted);
            return toResponse(attemptId, persisted);
        } catch (RuntimeException exception) {
            if (storedFile != null) {
                storage.deleteQuietly(storedFile.storageKey());
            }
            FileOperationException operationException = normalize(exception);
            markFailed(attemptId, operationException);
            throw operationException;
        }
    }

    private void markSucceeded(
            Long attemptId,
            PersistedFileVersion persisted) {
        try {
            attemptService.succeed(
                    attemptId,
                    persisted.fileId(),
                    persisted.fileVersionId());
        } catch (RuntimeException exception) {
            log.error(
                    "文件已保存，但更新上传记录失败，attemptId={}",
                    attemptId,
                    exception);
        }
    }

    private void markFailed(
            Long attemptId,
            FileOperationException operationException) {
        try {
            attemptService.fail(
                    attemptId,
                    operationException.getCode(),
                    operationException.getMessage());
        } catch (RuntimeException recorderException) {
            log.error(
                    "上传失败且上传记录更新失败，attemptId={}",
                    attemptId,
                    recorderException);
        }
    }

    private FileOperationException normalize(RuntimeException exception) {
        if (exception instanceof FileOperationException fileException) {
            return fileException;
        }
        return new FileOperationException(
                "UPLOAD_FAILED",
                HttpStatus.INTERNAL_SERVER_ERROR,
                "文件上传失败",
                exception);
    }

    private FileUploadResponse toResponse(
            Long attemptId,
            PersistedFileVersion persisted) {
        return new FileUploadResponse(
                attemptId,
                persisted.fileId(),
                persisted.fileVersionId(),
                persisted.versionNumber(),
                persisted.originalName(),
                persisted.sha256(),
                persisted.sizeBytes(),
                persisted.contentType());
    }
}
