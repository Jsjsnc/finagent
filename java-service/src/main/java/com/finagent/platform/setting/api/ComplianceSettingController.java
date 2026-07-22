package com.finagent.platform.setting.api;

import com.finagent.platform.auth.service.AuthenticatedActor;
import com.finagent.platform.setting.service.ComplianceSettingService;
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
@RequestMapping("/api/v1/system-settings/compliance")
@SecurityRequirement(name = "bearerAuth")
public class ComplianceSettingController {

    private final ComplianceSettingService service;

    public ComplianceSettingController(ComplianceSettingService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('setting:read')")
    public List<ComplianceSettingResponse> list(@AuthenticationPrincipal Jwt jwt) {
        return service.list(AuthenticatedActor.from(jwt));
    }

    @PutMapping("/{key}")
    @PreAuthorize("hasAuthority('setting:manage')")
    public ComplianceSettingResponse update(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String key,
            @Valid @RequestBody UpdateComplianceSettingRequest request) {
        return service.update(AuthenticatedActor.from(jwt), key, request);
    }
}
