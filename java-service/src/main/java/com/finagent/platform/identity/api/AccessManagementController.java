package com.finagent.platform.identity.api;

import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.identity.service.AccessManagementService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/access-management")
@SecurityRequirement(name = "bearerAuth")
@PreAuthorize("hasAuthority('admin:user')")
public class AccessManagementController {

    private final AccessManagementService service;

    public AccessManagementController(AccessManagementService service) {
        this.service = service;
    }

    @GetMapping("/users")
    public List<AccessUserResponse> users(@AuthenticationPrincipal Jwt jwt) {
        return service.users(AuthenticatedActor.from(jwt));
    }

    @GetMapping("/roles")
    public List<AccessRoleResponse> roles() {
        return service.roles();
    }

    @PutMapping("/users/{userId}/roles")
    public AccessUserResponse updateRoles(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long userId,
            @Valid @RequestBody UpdateUserRolesRequest request) {
        return service.updateRoles(
                AuthenticatedActor.from(jwt),
                userId,
                request);
    }
}
