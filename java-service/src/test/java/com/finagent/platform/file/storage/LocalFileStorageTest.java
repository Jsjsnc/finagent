package com.finagent.platform.file.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.finagent.platform.config.FinAgentProperties;
import com.finagent.platform.file.service.FileOperationException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.MockMultipartFile;

class LocalFileStorageTest {

    @TempDir
    private Path temporaryDirectory;

    private LocalFileStorage storage;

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
                        temporaryDirectory,
                        1024));
        storage = new LocalFileStorage(properties);
    }

    @Test
    void shouldStoreHashAndLoadOriginalContent() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "finance.xlsx",
                "application/octet-stream",
                "finagent".getBytes(StandardCharsets.UTF_8));

        StoredFile stored = storage.store(10L, file, ".xlsx");
        Resource resource = storage.load(stored.storageKey());

        assertThat(stored.storageKey())
                .startsWith("organization-10/")
                .endsWith(".xlsx")
                .doesNotContain("finance.xlsx");
        assertThat(stored.sha256())
                .isEqualTo("b0262c9faf9d7b1a128042860820230390b661781c700fbdc5a16441197afc45");
        assertThat(stored.sizeBytes()).isEqualTo(8);
        assertThat(resource.getContentAsString(StandardCharsets.UTF_8))
                .isEqualTo("finagent");
    }

    @Test
    void shouldRejectStoragePathTraversal() {
        assertThatThrownBy(() -> storage.load("../outside.xlsx"))
                .isInstanceOf(FileOperationException.class)
                .extracting(exception ->
                        ((FileOperationException) exception).getCode())
                .isEqualTo("INVALID_STORAGE_KEY");
    }

    @Test
    void shouldDeleteStoredFileDuringCompensation() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "finance.xlsx",
                "application/octet-stream",
                "content".getBytes(StandardCharsets.UTF_8));
        StoredFile stored = storage.store(10L, file, ".xlsx");

        storage.deleteQuietly(stored.storageKey());

        assertThatThrownBy(() -> storage.load(stored.storageKey()))
                .isInstanceOf(FileOperationException.class)
                .extracting(exception ->
                        ((FileOperationException) exception).getCode())
                .isEqualTo("STORED_FILE_NOT_FOUND");
    }
}
