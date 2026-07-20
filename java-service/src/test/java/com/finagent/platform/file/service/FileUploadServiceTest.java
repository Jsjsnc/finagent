package com.finagent.platform.file.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.config.FinAgentProperties;
import com.finagent.platform.file.api.FileUploadResponse;
import com.finagent.platform.file.storage.FileStorage;
import com.finagent.platform.file.storage.StoredFile;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
class FileUploadServiceTest {

    @Mock
    private FileStorage storage;

    @Mock
    private FileMetadataService metadataService;

    @Mock
    private FileUploadAttemptService attemptService;

    private FileUploadService uploadService;
    private FileUploadValidator validator;
    private AuthenticatedActor actor;
    private MockMultipartFile multipartFile;

    @BeforeEach
    void setUp() {
        FinAgentProperties properties = new FinAgentProperties(
                new FinAgentProperties.Security(
                        "01234567890123456789012345678901",
                        "https://finagent.test",
                        60),
                new FinAgentProperties.Bootstrap(
                        false,
                        "admin",
                        "",
                        "系统管理员"),
                new FinAgentProperties.Storage(
                        Path.of("build/test-storage"),
                        1024));
        validator = new FileUploadValidator(properties);
        uploadService = new FileUploadService(
                validator,
                storage,
                metadataService,
                attemptService);
        actor = new AuthenticatedActor(100L, 10L);
        multipartFile = new MockMultipartFile(
                "file",
                "finance.xlsx",
                "application/octet-stream",
                "content".getBytes());
    }

    @Test
    void shouldCreateFileAndCompleteAttempt() {
        StoredFile stored = new StoredFile("key.xlsx", "abc123", 7);
        PersistedFileVersion persisted = new PersistedFileVersion(
                20L,
                30L,
                1,
                "finance.xlsx",
                "abc123",
                7,
                "application/octet-stream");
        when(attemptService.start(
                actor,
                null,
                "finance.xlsx",
                "application/octet-stream",
                7)).thenReturn(40L);
        when(storage.store(10L, multipartFile, ".xlsx"))
                .thenReturn(stored);
        when(metadataService.createFile(
                actor,
                validator.validate(multipartFile),
                stored)).thenReturn(persisted);

        FileUploadResponse response = uploadService.createFile(
                actor,
                multipartFile);

        assertThat(response.uploadAttemptId()).isEqualTo(40L);
        assertThat(response.fileId()).isEqualTo(20L);
        assertThat(response.versionNumber()).isEqualTo(1);
        verify(attemptService).succeed(40L, 20L, 30L);
        verify(storage, never()).deleteQuietly("key.xlsx");
    }

    @Test
    void shouldDeleteStoredFileAndRecordMetadataFailure() {
        StoredFile stored = new StoredFile("key.xlsx", "abc123", 7);
        FileOperationException duplicate = new FileOperationException(
                "DUPLICATE_FILE_VERSION",
                HttpStatus.CONFLICT,
                "上传内容与已有版本完全相同");
        when(attemptService.start(
                actor,
                20L,
                "finance.xlsx",
                "application/octet-stream",
                7)).thenReturn(40L);
        when(storage.store(10L, multipartFile, ".xlsx"))
                .thenReturn(stored);
        when(metadataService.addVersion(
                actor,
                20L,
                validator.validate(multipartFile),
                stored)).thenThrow(duplicate);

        assertThatThrownBy(() -> uploadService.addVersion(
                actor,
                20L,
                multipartFile))
                .isSameAs(duplicate);
        verify(storage).deleteQuietly("key.xlsx");
        verify(attemptService).fail(
                40L,
                "DUPLICATE_FILE_VERSION",
                "上传内容与已有版本完全相同");
    }

    @Test
    void shouldRecordValidationFailureWithoutCallingStorage() {
        MockMultipartFile unsupported = new MockMultipartFile(
                "file",
                "script.exe",
                "application/octet-stream",
                "content".getBytes());
        when(attemptService.start(
                actor,
                null,
                "script.exe",
                "application/octet-stream",
                7)).thenReturn(40L);

        assertThatThrownBy(() -> uploadService.createFile(actor, unsupported))
                .isInstanceOf(FileOperationException.class)
                .extracting(exception ->
                        ((FileOperationException) exception).getCode())
                .isEqualTo("UNSUPPORTED_FILE_TYPE");
        verify(attemptService).fail(
                40L,
                "UNSUPPORTED_FILE_TYPE",
                "仅支持 xlsx、xls 和 csv 财务文件");
        verify(storage, never()).store(
                10L,
                unsupported,
                ".exe");
    }
}
