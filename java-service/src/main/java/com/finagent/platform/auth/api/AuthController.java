package com.finagent.platform.auth.api;

import com.finagent.platform.auth.service.AuthService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(
            @Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @GetMapping("/me")
    @SecurityRequirement(name = "bearerAuth")
    public AuthenticatedUserResponse currentUser(
            @AuthenticationPrincipal Jwt jwt) {
        Number organizationId = jwt.getClaim("organization_id");

        return new AuthenticatedUserResponse(
                Long.valueOf(jwt.getSubject()),
                jwt.getClaimAsString("username"),
                jwt.getClaimAsString("display_name"),
                organizationId.longValue(),
                claimAsSet(jwt, "roles"),
                claimAsSet(jwt, "permissions"));
    }

    private Set<String> claimAsSet(Jwt jwt, String claimName) {
        List<String> values = jwt.getClaimAsStringList(claimName);
        return values == null ? Set.of() : new TreeSet<>(values);
    }
}
