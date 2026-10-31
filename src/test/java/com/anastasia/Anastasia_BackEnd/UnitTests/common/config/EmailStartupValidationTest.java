package com.anastasia.Anastasia_BackEnd.UnitTests.common.config;

import com.anastasia.Anastasia_BackEnd.common.config.EmailStartupValidation;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EmailStartupValidationTest {

    @Test
    void failsFastWhenEmailIsEnabledButSesConfigIsMissing() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("notification.email.enabled", "true")
                .withProperty("app.public.frontend-base-url", "https://app.anastasia.com");
        environment.setActiveProfiles("dev");

        EmailStartupValidation validation = new EmailStartupValidation(environment, true);

        IllegalStateException exception = assertThrows(IllegalStateException.class, () -> validation.validate());
        assertTrue(exception.getMessage().contains("app.email.from-address"));
        assertTrue(exception.getMessage().contains("aws.region"));
        assertTrue(exception.getMessage().contains("notification.email.recipient-allowlist"));
    }

    @Test
    void allowsStartupWhenRequiredSesConfigIsPresent() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("notification.email.enabled", "true")
                .withProperty("notification.email.recipient-allowlist", "owner@example.com")
                .withProperty("app.email.from-address", "noreply@dev.anastasisapp.com")
                .withProperty("aws.region", "us-east-2")
                .withProperty("app.public.frontend-base-url", "https://app.anastasia.com");
        environment.setActiveProfiles("dev");

        EmailStartupValidation validation = new EmailStartupValidation(environment, true);

        assertDoesNotThrow(() -> validation.validate());
    }

    @Test
    void skipsValidationForTestProfiles() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("notification.email.enabled", "true");
        environment.setActiveProfiles("test");

        EmailStartupValidation validation = new EmailStartupValidation(environment, true);

        assertDoesNotThrow(() -> validation.validate());
    }
}
