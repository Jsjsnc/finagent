package com.finagent.platform.setting.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.identity.model.OrganizationEntity;
import com.finagent.platform.identity.model.UserEntity;
import com.finagent.platform.identity.repository.UserRepository;
import com.finagent.platform.integration.service.IntegrationException;
import com.finagent.platform.operation.service.OperationLogService;
import com.finagent.platform.setting.api.UpdateComplianceSettingRequest;
import com.finagent.platform.setting.model.ComplianceSettingEntity;
import com.finagent.platform.setting.repository.ComplianceSettingRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ComplianceSettingServiceTest {

    @Mock ComplianceSettingRepository repository;
    @Mock UserRepository userRepository;
    @Mock OperationLogService operationLogService;

    private ComplianceSettingService service;

    @BeforeEach
    void setUp() {
        service = new ComplianceSettingService(repository, userRepository, operationLogService);
    }

    @Test
    void shouldValidateAndPersistOrganizationSettingWithOptimisticVersion() {
        AuthenticatedActor actor = new AuthenticatedActor(100L, 10L);
        ComplianceSettingEntity setting = mock(ComplianceSettingEntity.class);
        UserEntity updater = user(100L, 10L);
        AtomicReference<String> value = new AtomicReference<>("30");
        when(repository.findByOrganizationIdAndSettingKey(10L, "submission_deadline_days"))
                .thenReturn(Optional.of(setting));
        when(setting.getVersion()).thenReturn(2L, 3L);
        when(setting.getValueType()).thenReturn("INTEGER");
        when(setting.getSettingKey()).thenReturn("submission_deadline_days");
        when(setting.getDisplayName()).thenReturn("报销提交期限");
        when(setting.getSettingValue()).thenAnswer(invocation -> value.get());
        when(setting.getDescription()).thenReturn("费用发生后允许提交的天数");
        when(setting.getUpdatedBy()).thenReturn(updater);
        when(setting.getUpdatedAt()).thenReturn(Instant.parse("2026-07-22T00:00:00Z"));
        when(userRepository.findById(100L)).thenReturn(Optional.of(updater));
        when(repository.saveAndFlush(setting)).thenAnswer(invocation -> {
            value.set("45");
            return setting;
        });

        var response = service.update(
                actor,
                "submission_deadline_days",
                new UpdateComplianceSettingRequest(" 45 ", 2L));

        verify(setting).update("45", updater);
        assertThat(response.value()).isEqualTo("45");
        assertThat(response.version()).isEqualTo(3L);
        verify(operationLogService).recordSuccess(
                any(), any(), any(), any(), any(), any());
    }

    @Test
    void shouldRejectNonPositiveIntegerWithoutPersisting() {
        ComplianceSettingEntity setting = mock(ComplianceSettingEntity.class);
        when(repository.findByOrganizationIdAndSettingKey(10L, "submission_deadline_days"))
                .thenReturn(Optional.of(setting));
        when(setting.getVersion()).thenReturn(2L);
        when(setting.getValueType()).thenReturn("INTEGER");

        assertThatThrownBy(() -> service.update(
                new AuthenticatedActor(100L, 10L),
                "submission_deadline_days",
                new UpdateComplianceSettingRequest("0", 2L)))
                .isInstanceOf(IntegrationException.class)
                .hasMessageContaining("大于 0");

        verify(repository, never()).saveAndFlush(any());
    }

    private UserEntity user(Long userId, Long organizationId) {
        UserEntity user = mock(UserEntity.class);
        OrganizationEntity organization = mock(OrganizationEntity.class);
        when(user.getId()).thenReturn(userId);
        when(user.getDisplayName()).thenReturn("系统管理员");
        when(user.getOrganization()).thenReturn(organization);
        when(organization.getId()).thenReturn(organizationId);
        return user;
    }
}
