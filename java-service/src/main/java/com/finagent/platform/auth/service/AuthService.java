package com.finagent.platform.auth.service;

import com.finagent.platform.auth.api.AuthenticatedUserResponse;
import com.finagent.platform.auth.api.LoginRequest;
import com.finagent.platform.auth.api.LoginResponse;
import com.finagent.platform.identity.model.UserEntity;
import com.finagent.platform.identity.model.UserStatus;
import com.finagent.platform.identity.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserAuthorityExtractor authorityExtractor;
    private final JwtTokenService jwtTokenService;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            UserAuthorityExtractor authorityExtractor,
            JwtTokenService jwtTokenService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authorityExtractor = authorityExtractor;
        this.jwtTokenService = jwtTokenService;
    }

    public LoginResponse login(LoginRequest request) {
        String username = request.username().trim();

        UserEntity user = userRepository.findByUsername(username)
                .orElseThrow(InvalidCredentialsException::new);

        boolean active = user.getStatus() == UserStatus.ACTIVE;
        boolean passwordMatches = passwordEncoder.matches(
                request.password(),
                user.getPasswordHash());

        if (!active || !passwordMatches) {
            throw new InvalidCredentialsException();
        }

        UserAuthorities authorities = authorityExtractor.extract(user);
        IssuedToken token = jwtTokenService.issue(user, authorities);

        AuthenticatedUserResponse authenticatedUser =
                new AuthenticatedUserResponse(
                        user.getId(),
                        user.getUsername(),
                        user.getDisplayName(),
                        user.getOrganization().getId(),
                        authorities.roles(),
                        authorities.permissions());

        return LoginResponse.bearer(
                token.value(),
                token.expiresInSeconds(),
                authenticatedUser);
    }
}