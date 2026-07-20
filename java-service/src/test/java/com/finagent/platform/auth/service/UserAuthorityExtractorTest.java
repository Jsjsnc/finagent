package com.finagent.platform.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.finagent.platform.identity.model.PermissionEntity;
import com.finagent.platform.identity.model.RoleEntity;
import com.finagent.platform.identity.model.UserEntity;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class UserAuthorityExtractorTest {

    @Mock
    private UserEntity user;

    @Mock
    private RoleEntity adminRole;

    @Mock
    private RoleEntity auditorRole;

    @Mock
    private PermissionEntity fileReadPermission;

    @Mock
    private PermissionEntity fileUploadPermission;

    @InjectMocks
    private UserAuthorityExtractor extractor;

    @Test
    void shouldExtractRolesAndDeduplicatedPermissions() {
        when(user.getRoles()).thenReturn(Set.of(adminRole, auditorRole));

        when(adminRole.getCode()).thenReturn("ADMIN");
        when(auditorRole.getCode()).thenReturn("AUDITOR");

        when(adminRole.getPermissions())
                .thenReturn(Set.of(fileReadPermission, fileUploadPermission));

        when(auditorRole.getPermissions())
                .thenReturn(Set.of(fileReadPermission));

        when(fileReadPermission.getCode()).thenReturn("file:read");
        when(fileUploadPermission.getCode()).thenReturn("file:upload");

        UserAuthorities result = extractor.extract(user);

        assertThat(result.roles())
                .containsExactly("ADMIN", "AUDITOR");

        assertThat(result.permissions())
                .containsExactly("file:read", "file:upload");

        assertThat(result.grantedAuthorities())
                .containsExactly(
                        "ROLE_ADMIN",
                        "ROLE_AUDITOR",
                        "file:read",
                        "file:upload");
    }
}