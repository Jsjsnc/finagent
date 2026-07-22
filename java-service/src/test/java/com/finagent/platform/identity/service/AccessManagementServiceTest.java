package com.finagent.platform.identity.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.identity.api.UpdateUserRolesRequest;
import com.finagent.platform.identity.model.RoleEntity;
import com.finagent.platform.identity.model.UserEntity;
import com.finagent.platform.identity.model.UserStatus;
import com.finagent.platform.identity.repository.RoleRepository;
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

@ExtendWith(MockitoExtension.class)
class AccessManagementServiceTest {

    @Mock UserRepository userRepository;
    @Mock RoleRepository roleRepository;
    @Mock OperationLogService operationLogService;

    private AccessManagementService service;

    @BeforeEach
    void setUp() {
        service = new AccessManagementService(
                userRepository,
                roleRepository,
                operationLogService);
    }

    @Test
    void shouldReplaceRolesOnlyWithinActorsOrganization() {
        AuthenticatedActor actor = new AuthenticatedActor(100L, 10L);
        UserEntity target = mock(UserEntity.class);
        RoleEntity auditor = role("AUDITOR");
        RoleEntity reviewer = role("REVIEWER");
        AtomicReference<Set<RoleEntity>> assignedRoles = new AtomicReference<>(Set.of());
        when(userRepository.findByIdAndOrganizationId(501L, 10L))
                .thenReturn(Optional.of(target));
        when(target.getVersion()).thenReturn(2L, 3L);
        when(target.getId()).thenReturn(501L);
        when(target.getUsername()).thenReturn("finance-reviewer");
        when(target.getDisplayName()).thenReturn("财务复核员");
        when(target.getStatus()).thenReturn(UserStatus.ACTIVE);
        when(target.getRoles()).thenAnswer(invocation -> assignedRoles.get());
        when(roleRepository.findAllByCodeIn(Set.of("AUDITOR", "REVIEWER")))
                .thenReturn(List.of(auditor, reviewer));
        doAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            Set<RoleEntity> roles = invocation.getArgument(0);
            assignedRoles.set(roles);
            return null;
        }).when(target).replaceRoles(any());
        when(userRepository.saveAndFlush(target)).thenReturn(target);

        var response = service.updateRoles(
                actor,
                501L,
                new UpdateUserRolesRequest(Set.of(" auditor ", "reviewer"), 2L));

        verify(target).replaceRoles(any());
        assertThat(response.roles()).containsExactly("AUDITOR", "REVIEWER");
        verify(operationLogService).recordSuccess(
                any(), any(), any(), any(), any(), any());
    }

    private RoleEntity role(String code) {
        RoleEntity role = mock(RoleEntity.class);
        when(role.getCode()).thenReturn(code);
        return role;
    }
}
