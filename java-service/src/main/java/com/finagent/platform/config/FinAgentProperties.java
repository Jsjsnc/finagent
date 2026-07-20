package com.finagent.platform.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.nio.file.Path;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "finagent")
public record FinAgentProperties(
        @Valid @NotNull Security security,
        @Valid @NotNull Bootstrap bootstrap,
        @Valid @NotNull Storage storage) {

    public record Security(
            @NotBlank @Size(min = 32) String jwtSecret,
            @NotBlank String issuer,
            @Min(5) long accessTokenMinutes) {
    }

    public record Bootstrap(
            boolean enabled,
            @NotBlank String username,
            String password,
            @NotBlank String displayName) {
    }

    public record Storage(
            @NotNull Path root,
            @Min(1) long maxFileSizeBytes) {
    }
}
