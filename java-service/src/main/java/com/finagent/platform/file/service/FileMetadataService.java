package com.finagent.platform.file.service;

import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.file.model.FileVersionEntity;
import com.finagent.platform.file.model.FinancialFileEntity;
import com.finagent.platform.file.model.FinancialFileStatus;
import com.finagent.platform.file.repository.FileVersionRepository;
import com.finagent.platform.file.repository.FinancialFileRepository;
import com.finagent.platform.file.storage.StoredFile;
import com.finagent.platform.identity.model.OrganizationEntity;
import com.finagent.platform.identity.model.UserEntity;
import com.finagent.platform.identity.repository.OrganizationRepository;
import com.finagent.platform.identity.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FileMetadataService {

    private final FinancialFileRepository fileRepository;
    private final FileVersionRepository versionRepository;
    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;

    public FileMetadataService(
            FinancialFileRepository fileRepository,
            FileVersionRepository versionRepository,
            OrganizationRepository organizationRepository,
            UserRepository userRepository) {
        this.fileRepository = fileRepository;
        this.versionRepository = versionRepository;
        this.organizationRepository = organizationRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public PersistedFileVersion createFile(
            AuthenticatedActor actor,
            UploadFileMetadata metadata,
            StoredFile storedFile) {
        OrganizationEntity organization = organizationRepository
                .findById(actor.organizationId())
                .orElseThrow(() -> unauthorizedActor());
        UserEntity user = loadActor(actor);

        FinancialFileEntity file = fileRepository.save(
                FinancialFileEntity.create(
                        organization,
                        user,
                        metadata.originalName()));
        FileVersionEntity version = versionRepository.save(
                createVersion(
                        file,
                        1,
                        metadata,
                        storedFile,
                        user));
        return persisted(file, version);
    }

    @Transactional
    public PersistedFileVersion addVersion(
            AuthenticatedActor actor,
            Long fileId,
            UploadFileMetadata metadata,
            StoredFile storedFile) {
        FinancialFileEntity file = fileRepository
                .findForUpdate(fileId, actor.organizationId())
                .orElseThrow(() -> fileNotFound(fileId));
        if (file.getStatus() != FinancialFileStatus.ACTIVE) {
            throw new FileOperationException(
                    "FILE_NOT_ACTIVE",
                    HttpStatus.CONFLICT,
                    "已归档文件不能创建新版本");
        }
        if (versionRepository.existsByFileIdAndSha256(
                fileId,
                storedFile.sha256())) {
            throw new FileOperationException(
                    "DUPLICATE_FILE_VERSION",
                    HttpStatus.CONFLICT,
                    "上传内容与已有版本完全相同");
        }

        UserEntity user = loadActor(actor);
        int versionNumber = file.allocateNextVersion();
        FileVersionEntity version = versionRepository.save(
                createVersion(
                        file,
                        versionNumber,
                        metadata,
                        storedFile,
                        user));
        return persisted(file, version);
    }

    private UserEntity loadActor(AuthenticatedActor actor) {
        UserEntity user = userRepository.findById(actor.userId())
                .orElseThrow(() -> unauthorizedActor());
        if (!user.getOrganization().getId().equals(actor.organizationId())) {
            throw unauthorizedActor();
        }
        return user;
    }

    private FileVersionEntity createVersion(
            FinancialFileEntity file,
            int versionNumber,
            UploadFileMetadata metadata,
            StoredFile storedFile,
            UserEntity user) {
        return FileVersionEntity.create(
                file,
                versionNumber,
                metadata.originalName(),
                storedFile.storageKey(),
                storedFile.sha256(),
                storedFile.sizeBytes(),
                metadata.contentType(),
                user);
    }

    private PersistedFileVersion persisted(
            FinancialFileEntity file,
            FileVersionEntity version) {
        return new PersistedFileVersion(
                file.getId(),
                version.getId(),
                version.getVersionNumber(),
                version.getOriginalName(),
                version.getSha256(),
                version.getSizeBytes(),
                version.getContentType());
    }

    private FileOperationException unauthorizedActor() {
        return new FileOperationException(
                "AUTHENTICATED_USER_NOT_FOUND",
                HttpStatus.UNAUTHORIZED,
                "当前登录用户不存在或组织信息不一致");
    }

    private FileOperationException fileNotFound(Long fileId) {
        return new FileOperationException(
                "FINANCIAL_FILE_NOT_FOUND",
                HttpStatus.NOT_FOUND,
                "财务文件不存在：" + fileId);
    }
}
