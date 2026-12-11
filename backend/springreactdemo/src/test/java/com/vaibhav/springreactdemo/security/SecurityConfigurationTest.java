package com.vaibhav.springreactdemo.security;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;

class SecurityConfigurationTest {

    @Test
    void corsRejectsWildcardOriginWhenCredentialsAreEnabled() {
        SecurityConfiguration configuration = new SecurityConfiguration();

        assertThrows(IllegalStateException.class,
                () -> configuration.corsConfigurationSource(new MockEnvironment(), "*"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://localhost:5173,*", "*,http://127.0.0.1:5173",
            "http://localhost:5173, *, http://127.0.0.1:5173"})
    void corsRejectsMixedWildcardOrigins(String origins) {
        var environment = new MockEnvironment();
        environment.setActiveProfiles("dev");
        var exception = assertThrows(IllegalStateException.class,
                () -> new SecurityConfiguration().corsConfigurationSource(environment, origins));
        assertTrue("CORS_ALLOWED_ORIGINS must contain exact origins; '*' is not allowed".equals(exception.getMessage()),
                "Mixed wildcard origins must fail before serving requests, even in dev");
    }

    static Stream<Arguments> missingNonDevOrigins() {
        return Stream.of("default", "production").flatMap(profile -> Stream.of("", " ", "\t")
                .map(origins -> Arguments.of(profile, origins)));
    }

    @ParameterizedTest
    @MethodSource("missingNonDevOrigins")
    void corsRequiresConfiguredOriginsOutsideDevAndTest(String profile, String origins) {
        var environment = new MockEnvironment();
        if (!"default".equals(profile)) {
            environment.setActiveProfiles(profile);
        }
        var exception = assertThrows(IllegalStateException.class,
                () -> new SecurityConfiguration().corsConfigurationSource(environment, origins));
        assertTrue("CORS_ALLOWED_ORIGINS must be configured outside dev and test profiles".equals(exception.getMessage()),
                "Missing origins must fail with the actionable configuration message");
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://catalogue.example", "https://catalogue.example/",
            "https://catalogue.example,https://other.example", "https://name@catalogue.example"})
    void demoCorsRejectsAnythingOtherThanOneBareHttpsOrigin(String origin) {
        var environment = new MockEnvironment();
        environment.setActiveProfiles("demo");
        assertThrows(IllegalStateException.class,
                () -> new SecurityConfiguration().corsConfigurationSource(environment, origin));
    }

    @Test
    void demoCorsAllowsOnlyTheConfiguredHttpsHost() {
        var environment = new MockEnvironment();
        environment.setActiveProfiles("demo");
        var source = new SecurityConfiguration().corsConfigurationSource(environment, "https://catalogue.example");
        var configuration = source.getCorsConfiguration(new MockHttpServletRequest("GET", "/api/v1/products"));
        assertTrue(configuration != null && List.of("https://catalogue.example").equals(configuration.getAllowedOrigins()));
    }

    @Test
    void corsAcceptsExplicitOriginsOutsideDevAndTest() {
        var environment = new MockEnvironment();
        environment.setActiveProfiles("production");
        var source = new SecurityConfiguration().corsConfigurationSource(environment,
                "http://localhost:5173,http://127.0.0.1:5173");
        var configuration = source.getCorsConfiguration(new MockHttpServletRequest("GET", "/api/v1/products"));
        assertTrue(configuration != null, "Exact production origins must produce a configuration");
        assertTrue(List.of("http://localhost:5173", "http://127.0.0.1:5173").equals(configuration.getAllowedOrigins()),
                "Explicit origins must be retained exactly, without wildcard expansion");
        assertTrue(Boolean.TRUE.equals(configuration.getAllowCredentials()), "Exact origins must permit credentials");
        assertTrue(configuration.getAllowedMethods() != null && Set.copyOf(configuration.getAllowedMethods())
                .equals(Set.of("GET", "POST", "PUT", "DELETE", "OPTIONS")), "Methods must remain allowlisted");
    }
}
