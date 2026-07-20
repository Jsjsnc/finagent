package com.finagent.platform.file.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.file.model.FinancialFileEntity;
import com.finagent.platform.file.model.FinancialFileStatus;
import com.finagent.platform.file.repository.FileVersionRepository;
import com.finagent.platform.file.repository.FinancialFileRepository;
import com.finagent.platform.file.storage.StoredFile;
import com.finagent.platform.identity.repository.OrganizationRepository;
import com.finagent.platform.identity.repository.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FileMetadataServiceTest {

    @Mock
    private FinancialFileRepository fileRepository;

    @Mock
    private FileVersionRepository versionRepository;

    @Mock
    private OrganizationRepository organizationRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private FinancialFileEntity file;

    private FileMetadataService metadataService;

    @BeforeEach
    void setUp() {
        metadataService = new FileMetadataService(
                fileRepository,
                versionRepository,
                organizationRepository,
                userRepository);
    }

    @Test
    void shouldScopeVersionUploadToActorOrganization() {
        AuthenticatedActor actor = new AuthenticatedActor(100L, 10L);
        when(fileRepository.findForUpdate(20L, 10L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> metadataService.addVersion(
                actor,
                20L,
                metadata(),
                storedFile()))
                .isInstanceOf(FileOperationException.class)
                .extracting(exception ->
                        ((FileOperationException) exception).getCode())
                .isEqualTo("FINANCIAL_FILE_NOT_FOUND");
        verify(fileRepository).findForUpdate(20L, 10L);
        verifyNoInteractions(versionRepository, userRepository);
    }

    @Test
    void shouldRejectDuplicateContentBeforeAllocatingVersion() {
        AuthenticatedActor actor = new AuthenticatedActor(100L, 10L);
        when(fileRepository.findForUpdate(20L, 10L))
                .thenReturn(Optional.of(file));
        when(file.getStatus()).thenReturn(FinancialFileStatus.ACTIVE);
        when(versionRepository.existsByFileIdAndSha256(20L, "abc123"))
                .thenReturn(true);

        assertThatThrownBy(() -> metadataService.addVersion(
                actor,
                20L,
                metadata(),
                storedFile()))
                .isInstanceOf(FileOperationException.class)
                .extracting(exception ->
                        ((FileOperationException) exception).getCode())
                .isEqualTo("DUPLICATE_FILE_VERSION");
        verifyNoInteractions(userRepository);
    }

    private UploadFileMetadata metadata() {
        return new UploadFileMetadata(
                "finance.xlsx",
                ".xlsx",
                "application/octet-stream",
                7);
    }

    private StoredFile storedFile() {
        return new StoredFile("key.xlsx", "abc123", 7);
    }
}
