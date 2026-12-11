package com.vaibhav.springreactdemo.security;

import java.net.URI;
import java.nio.charset.StandardCharsets;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

@Configuration(proxyBeanMethods = false)
@Profile("demo")
class DemoConfigurationValidation {

    @Bean
    static BeanFactoryPostProcessor validateDemoConfiguration(Environment environment) {
        // Run before Mongo, web, and bootstrap beans are instantiated.
        return ignored -> validate(environment);
    }

    static void validate(Environment environment) {
        if (environment.acceptsProfiles(Profiles.of("dev", "test"))) {
            throw new IllegalStateException("The demo profile cannot run with dev or test");
        }
        String jwt = required(environment, "app.security.jwt.secret", "JWT_SECRET");
        if (jwt.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("JWT_SECRET must be at least 32 UTF-8 bytes");
        }

        validatePasswords(required(environment, "DEMO_ADMIN_PASSWORD", "DEMO_ADMIN_PASSWORD"),
                required(environment, "DEMO_USER_PASSWORD", "DEMO_USER_PASSWORD"));

        String host = required(environment, "APP_HOST", "APP_HOST");
        String expectedOrigin = "https://" + host;
        requireHttpsOrigin(expectedOrigin);
        if (!expectedOrigin.equals(required(environment, "app.security.cors.allowed-origins", "Demo CORS origin"))) {
            throw new IllegalStateException("The demo CORS origin must exactly match HTTPS APP_HOST");
        }

        required(environment, "spring.mongodb.uri", "MONGODB_URI");
    }

    private static String required(Environment environment, String property, String label) {
        String value;
        try {
            value = environment.getProperty(property);
        } catch (IllegalArgumentException ignored) {
            // A failed placeholder resolution can include configuration values.
            value = null;
        }
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(label + " is required for the demo profile");
        }
        return value;
    }

    static void validatePasswords(String adminPassword, String demoPassword) {
        validatePassword(adminPassword, "DEMO_ADMIN_PASSWORD");
        validatePassword(demoPassword, "DEMO_USER_PASSWORD");
        if (adminPassword.equals(demoPassword)) {
            throw new IllegalStateException("Demo bootstrap passwords must be distinct");
        }
    }

    private static void validatePassword(String password, String variable) {
        if (password.isBlank() || password.length() < 16
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalStateException(variable + " must be at least 16 characters and at most 72 UTF-8 bytes");
        }
    }

    static void requireHttpsOrigin(String configuredOrigin) {
        try {
            URI origin = URI.create(configuredOrigin);
            if ("https".equals(origin.getScheme()) && origin.getHost() != null
                    && configuredOrigin.equals("https://" + origin.getHost())) {
                return;
            }
        } catch (IllegalArgumentException ignored) {
            // Do not echo configuration in startup errors.
        }
        throw new IllegalStateException("The demo CORS origin must be HTTPS with a bare APP_HOST");
    }
}
