package com.finagent.platform.file.service;

import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.file.api.FileUploadAttemptResponse;
import com.finagent.platform.file.model.FileUploadAttemptEntity;
import com.finagent.platform.file.repository.FileUploadAttemptRepository;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FileUploadAttemptService {

    private final FileUploadAttemptRepository repository;

    public FileUploadAttemptService(FileUploadAttemptRepository repository) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Long start(
            AuthenticatedActor actor,
            Long requestedFileId,
            String originalName,
            String contentType,
            long reportedSizeBytes) {
        FileUploadAttemptEntity attempt = FileUploadAttemptEntity.start(
                actor.organizationId(),
                actor.userId(),
                requestedFileId,
                originalName,
                contentType,
                Math.max(reportedSizeBytes, 0));
        return repository.save(attempt).getId();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void succeed(
            Long attemptId,
            Long fileId,
            Long fileVersionId) {
        FileUploadAttemptEntity attempt = find(attemptId);
        attempt.succeed(fileId, fileVersionId);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void fail(Long attemptId, String code, String message) {
        FileUploadAttemptEntity attempt = find(attemptId);
        attempt.fail(code, message);
    }

    @Transactional(readOnly = true)
    public List<FileUploadAttemptResponse> list(AuthenticatedActor actor) {
        return repository
                .findTop100ByOrganizationIdOrderByStartedAtDesc(
                        actor.organizationId())
                .stream()
                .map(FileUploadAttemptResponse::from)
                .toList();
    }

    private FileUploadAttemptEntity find(Long attemptId) {
        return repository.findById(attemptId)
                .orElseThrow(() -> new FileOperationException(
                        "UPLOAD_ATTEMPT_NOT_FOUND",
                        HttpStatus.NOT_FOUND,
                        "上传记录不存在"));
    }
}
