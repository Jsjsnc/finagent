package com.finagent.platform.auth.api;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

class LoginRequestValidationTest {

    private static final ValidatorFactory VALIDATOR_FACTORY =
            Validation.buildDefaultValidatorFactory();

    private static final Validator VALIDATOR =
            VALIDATOR_FACTORY.getValidator();

    @AfterAll
    static void closeValidatorFactory() {
        VALIDATOR_FACTORY.close();
    }

    @Test
    void shouldRejectBlankUsername() {
        LoginRequest request = new LoginRequest(" ", "valid-password");

        var violations = VALIDATOR.validate(request);

        assertThat(violations)
                .extracting(ConstraintViolation::getMessage)
                .contains("用户名不能为空");
    }

    @Test
    void shouldAcceptValidLoginRequest() {
        LoginRequest request = new LoginRequest("admin", "valid-password");

        var violations = VALIDATOR.validate(request);

        assertThat(violations).isEmpty();
    }
}