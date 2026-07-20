package com.finagent.platform.audit.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.finagent.platform.audit.api.AuditTaskDetailResponse;
import com.finagent.platform.audit.api.CreateAuditTaskRequest;
import com.finagent.platform.audit.api.TransitionAuditTaskRequest;
import com.finagent.platform.audit.model.AuditTaskEntity;
import com.finagent.platform.audit.model.AuditTaskState;
import com.finagent.platform.audit.model.TaskStateHistoryEntity;
import com.finagent.platform.audit.repository.AuditTaskRepository;
import com.finagent.platform.audit.repository.TaskStateHistoryRepository;
import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.file.model.FileVersionEntity;
import com.finagent.platform.file.model.FinancialFileEntity;
import com.finagent.platform.file.repository.FileVersionRepository;
import com.finagent.platform.identity.model.OrganizationEntity;
import com.finagent.platform.identity.model.UserEntity;
import com.finagent.platform.identity.repository.UserRepository;
import com.finagent.platform.operation.service.OperationLogService;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AuditTaskCommandServiceTest {

    @Mock
    private AuditTaskRepository auditTaskRepository;

    @Mock
    private TaskStateHistoryRepository historyRepository;

    @Mock
    private FileVersionRepository fileVersionRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private OperationLogService operationLogService;

    private AuditTaskCommandService service;

    @BeforeEach
    void setUp() {
        service = new AuditTaskCommandService(
                auditTaskRepository,
                historyRepository,
                fileVersionRepository,
                userRepository,
                operationLogService);
    }

    @Test
    void shouldCreateTaskForFileVersionInSameOrganization() {
        TestData data = testData(10L, 100L, 20L, 30L);
        AuthenticatedActor actor = new AuthenticatedActor(100L, 10L);
        when(fileVersionRepository.findById(30L))
                .thenReturn(Optional.of(data.fileVersion()));
        when(userRepository.findById(100L))
                .thenReturn(Optional.of(data.user()));
        when(auditTaskRepository.saveAndFlush(any()))
                .thenAnswer(invocation -> {
                    AuditTaskEntity task = invocation.getArgument(0);
                    ReflectionTestUtils.setField(task, "id", 501L);
                    return task;
                });
        AtomicReference<TaskStateHistoryEntity> savedHistory =
                new AtomicReference<>();
        when(historyRepository.saveAndFlush(any()))
                .thenAnswer(invocation -> {
                    TaskStateHistoryEntity history = invocation.getArgument(0);
                    ReflectionTestUtils.setField(history, "id", 601L);
                    savedHistory.set(history);
                    return history;
                });
        when(historyRepository.findAllByTaskIdOrderByCreatedAtAscIdAsc(501L))
                .thenAnswer(invocation -> List.of(savedHistory.get()));

        AuditTaskDetailResponse response = service.create(
                actor,
                new CreateAuditTaskRequest(30L, "  July expense audit  "),
                "request-create-1");

        assertThat(response.task().id()).isEqualTo(501L);
        assertThat(response.task().taskName()).isEqualTo("July expense audit");
        assertThat(response.task().currentState())
                .isEqualTo(AuditTaskState.UPLOADED);
        assertThat(response.stateHistory()).singleElement()
                .satisfies(history -> {
                    assertThat(history.fromState()).isNull();
                    assertThat(history.toState())
                            .isEqualTo(AuditTaskState.UPLOADED);
                    assertThat(history.reasonCode()).isEqualTo("TASK_CREATED");
                });
        verify(operationLogService).recordSuccess(
                eq(actor),
                eq("AUDIT_TASK_CREATE"),
                eq("AUDIT_TASK"),
                eq("501"),
                any(),
                eq("request-create-1"));
    }

    @Test
    void shouldHideFileVersionFromAnotherOrganization() {
        TestData data = testData(20L, 200L, 40L, 50L);
        AuthenticatedActor actor = new AuthenticatedActor(100L, 10L);
        when(fileVersionRepository.findById(50L))
                .thenReturn(Optional.of(data.fileVersion()));

        assertThatThrownBy(() -> service.create(
                actor,
                new CreateAuditTaskRequest(50L, "Cross-org task"),
                "request-create-2"))
                .isInstanceOf(AuditTaskException.class)
                .extracting("code")
                .isEqualTo("FILE_VERSION_NOT_FOUND");

        verify(auditTaskRepository, never()).saveAndFlush(any());
        verify(operationLogService).recordFailure(
                eq(actor),
                eq("AUDIT_TASK_CREATE"),
                eq("FILE_VERSION"),
                eq("50"),
                any(),
                eq("request-create-2"));
    }

    @Test
    void shouldTransitionWithExpectedVersionAndWriteHistory() {
        TestData data = testData(10L, 100L, 20L, 30L);
        AuditTaskEntity task = auditTask(data, 501L, 3L);
        AuthenticatedActor actor = new AuthenticatedActor(100L, 10L);
        when(auditTaskRepository.findByIdAndOrganizationId(501L, 10L))
                .thenReturn(Optional.of(task));
        when(auditTaskRepository.saveAndFlush(task))
                .thenAnswer(invocation -> {
                    ReflectionTestUtils.setField(task, "version", 4L);
                    return task;
                });
        AtomicReference<TaskStateHistoryEntity> savedHistory =
                new AtomicReference<>();
        when(historyRepository.saveAndFlush(any()))
                .thenAnswer(invocation -> {
                    TaskStateHistoryEntity history = invocation.getArgument(0);
                    savedHistory.set(history);
                    return history;
                });
        when(historyRepository.findAllByTaskIdOrderByCreatedAtAscIdAsc(501L))
                .thenAnswer(invocation -> List.of(savedHistory.get()));

        AuditTaskDetailResponse response = service.transition(
                actor,
                501L,
                new TransitionAuditTaskRequest(
                        AuditTaskState.PARSED,
                        3L,
                        "FILE_PARSED",
                        "Excel parsing completed"),
                "request-transition-1");

        assertThat(response.task().currentState())
                .isEqualTo(AuditTaskState.PARSED);
        assertThat(response.task().version()).isEqualTo(4L);
        assertThat(response.stateHistory()).singleElement()
                .satisfies(history -> {
                    assertThat(history.fromState())
                            .isEqualTo(AuditTaskState.UPLOADED);
                    assertThat(history.toState())
                            .isEqualTo(AuditTaskState.PARSED);
                    assertThat(history.reasonCode()).isEqualTo("FILE_PARSED");
                });
        verify(operationLogService).recordSuccess(
                eq(actor),
                eq("AUDIT_TASK_TRANSITION"),
                eq("AUDIT_TASK"),
                eq("501"),
                any(),
                eq("request-transition-1"));
    }

    @Test
    void shouldRejectStaleExpectedVersion() {
        TestData data = testData(10L, 100L, 20L, 30L);
        AuditTaskEntity task = auditTask(data, 501L, 3L);
        AuthenticatedActor actor = new AuthenticatedActor(100L, 10L);
        when(auditTaskRepository.findByIdAndOrganizationId(501L, 10L))
                .thenReturn(Optional.of(task));

        assertThatThrownBy(() -> service.transition(
                actor,
                501L,
                new TransitionAuditTaskRequest(
                        AuditTaskState.PARSED,
                        2L,
                        "FILE_PARSED",
                        null),
                "request-transition-2"))
                .isInstanceOf(AuditTaskException.class)
                .extracting("code")
                .isEqualTo("AUDIT_TASK_VERSION_CONFLICT");

        verify(auditTaskRepository, never()).saveAndFlush(any());
        verify(operationLogService).recordFailure(
                eq(actor),
                eq("AUDIT_TASK_TRANSITION"),
                eq("AUDIT_TASK"),
                eq("501"),
                any(),
                eq("request-transition-2"));
    }

    @Test
    void shouldRejectSkippedState() {
        TestData data = testData(10L, 100L, 20L, 30L);
        AuditTaskEntity task = auditTask(data, 501L, 0L);
        AuthenticatedActor actor = new AuthenticatedActor(100L, 10L);
        when(auditTaskRepository.findByIdAndOrganizationId(501L, 10L))
                .thenReturn(Optional.of(task));

        assertThatThrownBy(() -> service.transition(
                actor,
                501L,
                new TransitionAuditTaskRequest(
                        AuditTaskState.COMPLETED,
                        0L,
                        "SKIP_TO_END",
                        null),
                "request-transition-3"))
                .isInstanceOf(AuditTaskException.class)
                .extracting("code")
                .isEqualTo("INVALID_AUDIT_STATE_TRANSITION");

        verify(auditTaskRepository, never()).saveAndFlush(any());
    }

    private AuditTaskEntity auditTask(
            TestData data,
            Long taskId,
            long version) {
        AuditTaskEntity task = AuditTaskEntity.create(
                data.organization(),
                data.fileVersion(),
                "Expense audit",
                data.user());
        ReflectionTestUtils.setField(task, "id", taskId);
        ReflectionTestUtils.setField(task, "version", version);
        return task;
    }

    private TestData testData(
            Long organizationId,
            Long userId,
            Long fileId,
            Long fileVersionId) {
        OrganizationEntity organization = newEntity(
                OrganizationEntity.class,
                organizationId);
        UserEntity user = UserEntity.create(
                organization,
                "auditor-" + userId,
                "hash",
                "Auditor",
                Set.of());
        ReflectionTestUtils.setField(user, "id", userId);
        FinancialFileEntity file = FinancialFileEntity.create(
                organization,
                user,
                "expenses.xlsx");
        ReflectionTestUtils.setField(file, "id", fileId);
        FileVersionEntity fileVersion = FileVersionEntity.create(
                file,
                1,
                "expenses.xlsx",
                "org/file/v1.xlsx",
                "a".repeat(64),
                1024L,
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                user);
        ReflectionTestUtils.setField(fileVersion, "id", fileVersionId);
        return new TestData(organization, user, fileVersion);
    }

    private <T> T newEntity(Class<T> type, Long id) {
        try {
            var constructor = type.getDeclaredConstructor();
            constructor.setAccessible(true);
            T entity = constructor.newInstance();
            ReflectionTestUtils.setField(entity, "id", id);
            return entity;
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private record TestData(
            OrganizationEntity organization,
            UserEntity user,
            FileVersionEntity fileVersion) {
    }
}
