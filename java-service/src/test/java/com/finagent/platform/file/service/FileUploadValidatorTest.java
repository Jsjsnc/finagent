package com.finagent.platform.file.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.finagent.platform.config.FinAgentProperties;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class FileUploadValidatorTest {

    private FileUploadValidator validator;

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
                        10));
        validator = new FileUploadValidator(properties);
    }

    @Test
    void shouldNormalizeBrowserPathAndAcceptXlsx() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "C:\\fakepath\\报销明细.XLSX",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "content".getBytes());

        UploadFileMetadata metadata = validator.validate(file);

        assertThat(metadata.originalName()).isEqualTo("报销明细.XLSX");
        assertThat(metadata.extension()).isEqualTo(".xlsx");
        assertThat(metadata.reportedSizeBytes()).isEqualTo(7);
    }

    @Test
    void shouldRejectUnsupportedExtension() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "script.exe",
                "application/octet-stream",
                "content".getBytes());

        assertThatThrownBy(() -> validator.validate(file))
                .isInstanceOf(FileOperationException.class)
                .extracting(exception ->
                        ((FileOperationException) exception).getCode())
                .isEqualTo("UNSUPPORTED_FILE_TYPE");
    }

    @Test
    void shouldRejectFileOverConfiguredLimit() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "large.xlsx",
                "application/octet-stream",
                new byte[11]);

        assertThatThrownBy(() -> validator.validate(file))
                .isInstanceOf(FileOperationException.class)
                .extracting(exception ->
                        ((FileOperationException) exception).getCode())
                .isEqualTo("FILE_TOO_LARGE");
    }
}
