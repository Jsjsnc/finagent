package com.finagent.platform.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.finagent.platform.auth.api.LoginRequest;
import com.finagent.platform.auth.api.LoginResponse;
import com.finagent.platform.identity.model.OrganizationEntity;
import com.finagent.platform.identity.model.UserEntity;
import com.finagent.platform.identity.model.UserStatus;
import com.finagent.platform.identity.repository.UserRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private UserAuthorityExtractor authorityExtractor;

    @Mock
    private JwtTokenService jwtTokenService;

    @Mock
    private UserEntity user;

    @Mock
    private OrganizationEntity organization;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(
                userRepository,
                passwordEncoder,
                authorityExtractor,
                jwtTokenService);
    }

    @Test
    void shouldLoginActiveUserWithCorrectPassword() {
        LoginRequest request = new LoginRequest(" admin ", "correct-password");
        UserAuthorities authorities = new UserAuthorities(
                Set.of("ADMIN"),
                Set.of("file:read", "file:upload"));
        IssuedToken issuedToken = new IssuedToken(
                "test-token",
                3600,
                Instant.now().plusSeconds(3600));

        when(userRepository.findByUsername("admin"))
                .thenReturn(Optional.of(user));
        when(user.getStatus()).thenReturn(UserStatus.ACTIVE);
        when(user.getPasswordHash()).thenReturn("stored-hash");
        when(passwordEncoder.matches("correct-password", "stored-hash"))
                .thenReturn(true);
        when(authorityExtractor.extract(user)).thenReturn(authorities);
        when(jwtTokenService.issue(user, authorities)).thenReturn(issuedToken);
        when(user.getId()).thenReturn(100L);
        when(user.getUsername()).thenReturn("admin");
        when(user.getDisplayName()).thenReturn("系统管理员");
        when(user.getOrganization()).thenReturn(organization);
        when(organization.getId()).thenReturn(1L);

        LoginResponse response = authService.login(request);

        assertThat(response.accessToken()).isEqualTo("test-token");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresInSeconds()).isEqualTo(3600);
        assertThat(response.user().username()).isEqualTo("admin");
        assertThat(response.user().roles()).containsExactly("ADMIN");
        assertThat(response.user().permissions())
                .containsExactly("file:read", "file:upload");
    }

    @Test
    void shouldRejectWrongPassword() {
        LoginRequest request = new LoginRequest("admin", "wrong-password");

        when(userRepository.findByUsername("admin"))
                .thenReturn(Optional.of(user));
        when(user.getStatus()).thenReturn(UserStatus.ACTIVE);
        when(user.getPasswordHash()).thenReturn("stored-hash");
        when(passwordEncoder.matches("wrong-password", "stored-hash"))
                .thenReturn(false);

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("用户名或密码错误");
        verifyNoInteractions(authorityExtractor, jwtTokenService);
    }

    @Test
    void shouldRejectDisabledUser() {
        LoginRequest request = new LoginRequest("admin", "correct-password");

        when(userRepository.findByUsername("admin"))
                .thenReturn(Optional.of(user));
        when(user.getStatus()).thenReturn(UserStatus.DISABLED);
        when(user.getPasswordHash()).thenReturn("stored-hash");
        when(passwordEncoder.matches("correct-password", "stored-hash"))
                .thenReturn(true);

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("用户名或密码错误");
        verifyNoInteractions(authorityExtractor, jwtTokenService);
    }

    @Test
    void shouldRejectUnknownUser() {
        when(userRepository.findByUsername("missing"))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(
                new LoginRequest("missing", "password")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("用户名或密码错误");
        verifyNoInteractions(passwordEncoder, authorityExtractor, jwtTokenService);
    }
}
