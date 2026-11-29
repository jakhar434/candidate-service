package com.rajat.candidates.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * The two API users, read from configuration (app.security.*). Validated at startup,
 * so the application refuses to start with missing or blank credentials.
 */
@ConfigurationProperties(prefix = "app.security")
@Validated
public record SecurityUsersProperties(@Valid @NotNull Credentials admin, @Valid @NotNull Credentials viewer) {

    public record Credentials(@NotBlank String username, @NotBlank String password) {

        /** Never print the password, even if this object ends up in a log or error message. */
        @Override
        public String toString() {
            return "Credentials[username=" + username + ", password=****]";
        }
    }
}
