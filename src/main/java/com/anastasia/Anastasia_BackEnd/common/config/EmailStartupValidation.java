package com.anastasia.Anastasia_BackEnd.common.config;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

@Component
public class EmailStartupValidation {

    private final Environment environment;
    private final boolean validationEnabled;

    public EmailStartupValidation(
            Environment environment,
            @Value("${notification.email.startup-validation.enabled:true}") boolean validationEnabled
    ) {
        this.environment = environment;
        this.validationEnabled = validationEnabled;
    }

    @PostConstruct
    public void validate() {
        if (!validationEnabled || isTestProfile()) {
            return;
        }

        boolean emailEnabled = environment.getProperty("notification.email.enabled", Boolean.class, true);
        if (!emailEnabled) {
            return;
        }

        List<String> missing = new ArrayList<>();
        requireProperty("app.email.from-address", "APP_EMAIL_FROM_ADDRESS", missing);
        requireProperty("aws.region", "AWS_REGION", missing);
        requireProperty("app.public.frontend-base-url", "APP_FRONTEND_BASE_URL", missing);

        if (isNonProductionProfile()
                && environment.getProperty("notification.email.recipient-allowlist", "").isBlank()) {
            missing.add("notification.email.recipient-allowlist (env: NOTIFICATION_EMAIL_RECIPIENT_ALLOWLIST)");
        }

        if (!missing.isEmpty()) {
            String activeProfiles = Arrays.toString(environment.getActiveProfiles());
            throw new IllegalStateException(
                    "Email delivery is enabled but required configuration is missing for profiles "
                            + activeProfiles
                            + ": "
                            + String.join(", ", missing)
            );
        }
    }

    private void requireProperty(String propertyName, String envName, List<String> missing) {
        String value = environment.getProperty(propertyName);
        if (value == null || value.isBlank()) {
            missing.add(propertyName + " (env: " + envName + ")");
        }
    }

    private boolean isTestProfile() {
        return Arrays.stream(environment.getActiveProfiles())
                .map(profile -> profile.toLowerCase(Locale.ROOT))
                .anyMatch(profile -> "test".equals(profile) || "api-tests".equals(profile));
    }

    private boolean isNonProductionProfile() {
        return Arrays.stream(environment.getActiveProfiles())
                .map(profile -> profile.toLowerCase(Locale.ROOT))
                .anyMatch(profile -> "dev".equals(profile) || "staging".equals(profile));
    }
}
