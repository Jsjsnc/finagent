package com.finagent.platform.policy.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.identity.model.OrganizationEntity;
import com.finagent.platform.identity.model.UserEntity;
import com.finagent.platform.identity.repository.OrganizationRepository;
import com.finagent.platform.identity.repository.UserRepository;
import com.finagent.platform.operation.service.OperationLogService;
import com.finagent.platform.policy.api.PolicyVersionRequest;
import com.finagent.platform.policy.model.PolicyDocumentEntity;
import com.finagent.platform.policy.model.PolicyStatus;
import com.finagent.platform.policy.model.PolicyVersionEntity;
import com.finagent.platform.policy.repository.PolicyDocumentRepository;
import com.finagent.platform.policy.repository.PolicyVersionRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class PolicyServiceTest {

    @Mock PolicyDocumentRepository documentRepository;
    @Mock PolicyVersionRepository versionRepository;
    @Mock OrganizationRepository organizationRepository;
    @Mock UserRepository userRepository;
    @Mock OperationLogService operationLogService;

    private PolicyService service;

    @BeforeEach
    void setUp() {
        service = new PolicyService(
                documentRepository,
                versionRepository,
                organizationRepository,
                userRepository,
                operationLogService);
    }

    @Test
    void shouldCreatePublishedPolicyWithImmutableFirstVersion() {
        AuthenticatedActor actor = new AuthenticatedActor(100L, 10L);
        OrganizationEntity organization = mock(OrganizationEntity.class);
        UserEntity creator = mock(UserEntity.class);
        AtomicReference<PolicyVersionEntity> savedVersion = new AtomicReference<>();
        when(organization.getId()).thenReturn(10L);
        when(creator.getId()).thenReturn(100L);
        when(creator.getDisplayName()).thenReturn("制度管理员");
        when(creator.getOrganization()).thenReturn(organization);
        when(documentRepository.existsByOrganizationIdAndPolicyCode(10L, "EXP-001"))
                .thenReturn(false);
        when(organizationRepository.findById(10L)).thenReturn(Optional.of(organization));
        when(userRepository.findById(100L)).thenReturn(Optional.of(creator));
        when(documentRepository.saveAndFlush(any())).thenAnswer(invocation -> {
            PolicyDocumentEntity document = invocation.getArgument(0);
            ReflectionTestUtils.setField(document, "id", 501L);
            ReflectionTestUtils.setField(document, "createdAt", Instant.parse("2026-07-22T00:00:00Z"));
            ReflectionTestUtils.setField(document, "updatedAt", Instant.parse("2026-07-22T00:00:00Z"));
            return document;
        });
        when(versionRepository.saveAndFlush(any())).thenAnswer(invocation -> {
            PolicyVersionEntity version = invocation.getArgument(0);
            ReflectionTestUtils.setField(version, "id", 601L);
            ReflectionTestUtils.setField(version, "createdAt", Instant.parse("2026-07-22T00:00:00Z"));
            savedVersion.set(version);
            return version;
        });
        when(versionRepository.findAllByDocumentIdOrderByVersionNumberDesc(501L))
                .thenAnswer(invocation -> List.of(savedVersion.get()));

        var response = service.create(
                actor,
                new PolicyVersionRequest(
                        " exp-001 ",
                        " 费用报销管理制度 ",
                        " 费用报销 ",
                        "# 第一条\n员工应提交有效发票。",
                        LocalDate.of(2026, 7, 1),
                        null,
                        "首次发布",
                        PolicyStatus.PUBLISHED));

        assertThat(response.id()).isEqualTo(501L);
        assertThat(response.policyCode()).isEqualTo("EXP-001");
        assertThat(response.status()).isEqualTo("PUBLISHED");
        assertThat(response.currentVersionNumber()).isEqualTo(1);
        assertThat(response.versions()).singleElement().satisfies(version -> {
            assertThat(version.versionNumber()).isEqualTo(1);
            assertThat(version.contentMarkdown()).contains("有效发票");
            assertThat(version.createdByName()).isEqualTo("制度管理员");
        });
        verify(operationLogService).recordSuccess(
                any(), any(), any(), any(), any(), any());
    }
}
