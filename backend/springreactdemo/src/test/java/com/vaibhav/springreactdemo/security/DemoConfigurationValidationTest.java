package com.vaibhav.springreactdemo.security;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.mock.env.MockEnvironment;

class DemoConfigurationValidationTest {

    private static final String PRIVATE_MARKER = "private-fixture-marker";
    private static final String ADMIN = "sample-admin-bootstrap";

    @ParameterizedTest
    @MethodSource("invalidSettings")
    void invalidConfigurationStopsBeforeSingletonCreationWithoutEchoingValues(
            String key, String value, String expectedMessage) {
        var environment = validEnvironment().withProperty(key, value);
        var initialized = new AtomicBoolean();
        try (var context = context(environment, initialized)) {
            var failure = assertThrows(IllegalStateException.class, context::refresh);
            assertTrue(failure.getMessage().contains(expectedMessage));
            assertFalse(failure.toString().contains(PRIVATE_MARKER));
            assertNull(failure.getCause());
            assertFalse(initialized.get());
        }
    }

    static Stream<Arguments> invalidSettings() {
        return Stream.of(
                Arguments.of("JWT_SECRET", "", "JWT_SECRET is required"),
                Arguments.of("JWT_SECRET", PRIVATE_MARKER, "32 UTF-8 bytes"),
                Arguments.of("DEMO_ADMIN_PASSWORD", "", "DEMO_ADMIN_PASSWORD is required"),
                Arguments.of("DEMO_ADMIN_PASSWORD", "small", "16 characters"),
                Arguments.of("DEMO_USER_PASSWORD", "", "DEMO_USER_PASSWORD is required"),
                Arguments.of("DEMO_USER_PASSWORD", ADMIN, "must be distinct"),
                Arguments.of("APP_HOST", "", "APP_HOST is required"),
                Arguments.of("APP_HOST", "https://catalogue.example", "bare APP_HOST"),
                Arguments.of("APP_HOST", "catalogue.example/" + PRIVATE_MARKER, "bare APP_HOST"),
                Arguments.of("app.security.cors.allowed-origins", "", "Demo CORS origin is required"),
                Arguments.of("app.security.cors.allowed-origins", "https://other.example", "exactly match"),
                Arguments.of("MONGODB_URI", "", "MONGODB_URI is required"),
                Arguments.of("spring.mongodb.uri", "mongodb://" + PRIVATE_MARKER + "@${UNRESOLVED_HOST}",
                        "MONGODB_URI is required"));
    }

    @Test
    void validDemoSettingsAllowSingletonCreationWithoutConnectingToMongo() {
        var initialized = new AtomicBoolean();
        try (var context = context(validEnvironment(), initialized)) {
            context.refresh();
            assertTrue(initialized.get());
        }
    }

    @Test
    void devProfileIsNotSubjectToDemoSettings() {
        var environment = new MockEnvironment();
        environment.setActiveProfiles("dev");
        var initialized = new AtomicBoolean();
        try (var context = context(environment, initialized)) {
            context.refresh();
            assertTrue(initialized.get());
        }
    }

    private static MockEnvironment validEnvironment() {
        var environment = new MockEnvironment()
                .withProperty("JWT_SECRET", "unit-test-signing-key-at-least-32-bytes")
                .withProperty("app.security.jwt.secret", "${JWT_SECRET}")
                .withProperty("DEMO_ADMIN_PASSWORD", ADMIN)
                .withProperty("DEMO_USER_PASSWORD", "sample-demo-bootstrap")
                .withProperty("APP_HOST", "catalogue.example")
                .withProperty("app.security.cors.allowed-origins", "https://${APP_HOST}")
                .withProperty("MONGODB_URI", "mongodb://mongo.invalid/demo")
                .withProperty("spring.mongodb.uri", "${MONGODB_URI}");
        environment.setActiveProfiles("demo");
        return environment;
    }

    private static AnnotationConfigApplicationContext context(MockEnvironment environment, AtomicBoolean initialized) {
        var context = new AnnotationConfigApplicationContext();
        context.setEnvironment(environment);
        context.register(DemoConfigurationValidation.class);
        context.registerBean("singletonProbe", Object.class, () -> {
            initialized.set(true);
            return new Object();
        });
        return context;
    }
}
