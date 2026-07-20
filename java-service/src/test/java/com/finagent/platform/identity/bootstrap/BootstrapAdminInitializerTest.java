package com.finagent.platform.identity.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.finagent.platform.config.FinAgentProperties;
import com.finagent.platform.identity.model.OrganizationEntity;
import com.finagent.platform.identity.model.RoleEntity;
import com.finagent.platform.identity.model.UserEntity;
import com.finagent.platform.identity.repository.OrganizationRepository;
import com.finagent.platform.identity.repository.RoleRepository;
import com.finagent.platform.identity.repository.UserRepository;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class BootstrapAdminInitializerTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private OrganizationRepository organizationRepository;

    @Mock
    private RoleRepository roleRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private OrganizationEntity organization;

    @Mock
    private RoleEntity adminRole;

    @Test
    void shouldCreateAdminWithEncodedPassword() {
        BootstrapAdminInitializer initializer = initializer(
                true,
                "admin-password");

        when(userRepository.existsByUsername("admin")).thenReturn(false);
        when(organizationRepository.findByCode("FINAGENT_DEMO"))
                .thenReturn(Optional.of(organization));
        when(roleRepository.findByCode("ADMIN"))
                .thenReturn(Optional.of(adminRole));
        when(passwordEncoder.encode("admin-password"))
                .thenReturn("bcrypt-hash");

        initializer.run(null);

        ArgumentCaptor<UserEntity> captor =
                ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepository).save(captor.capture());
        UserEntity saved = captor.getValue();
        assertThat(saved.getUsername()).isEqualTo("admin");
        assertThat(saved.getDisplayName()).isEqualTo("系统管理员");
        assertThat(saved.getPasswordHash()).isEqualTo("bcrypt-hash");
        assertThat(saved.getOrganization()).isSameAs(organization);
        assertThat(saved.getRoles()).containsExactly(adminRole);
    }

    @Test
    void shouldSkipWhenBootstrapIsDisabled() {
        initializer(false, "").run(null);

        verifyNoInteractions(
                userRepository,
                organizationRepository,
                roleRepository,
                passwordEncoder);
    }

    @Test
    void shouldSkipWhenAdminAlreadyExists() {
        BootstrapAdminInitializer initializer = initializer(
                true,
                "admin-password");
        when(userRepository.existsByUsername("admin")).thenReturn(true);

        initializer.run(null);

        verify(userRepository, never()).save(any(UserEntity.class));
        verifyNoInteractions(
                organizationRepository,
                roleRepository,
                passwordEncoder);
    }

    @Test
    void shouldRejectEnabledBootstrapWithoutPassword() {
        BootstrapAdminInitializer initializer = initializer(true, " ");

        assertThatThrownBy(() -> initializer.run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("BOOTSTRAP_ADMIN_PASSWORD");
        verifyNoInteractions(
                userRepository,
                organizationRepository,
                roleRepository,
                passwordEncoder);
    }

    private BootstrapAdminInitializer initializer(
            boolean enabled,
            String password) {
        FinAgentProperties properties = new FinAgentProperties(
                new FinAgentProperties.Security(
                        "01234567890123456789012345678901",
                        "https://finagent.test",
                        60),
                new FinAgentProperties.Bootstrap(
                        enabled,
                        "admin",
                        password,
                        "系统管理员"),
                new FinAgentProperties.Storage(
                        Path.of("build/test-storage"),
                        20 * 1024 * 1024));

        return new BootstrapAdminInitializer(
                properties,
                userRepository,
                organizationRepository,
                roleRepository,
                passwordEncoder);
    }
}
