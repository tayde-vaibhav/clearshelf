package com.vaibhav.springreactdemo.security;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class TrustedWebProxyFilterTest {

    private static final String TOKEN = "a".repeat(64);

    @ParameterizedTest
    @MethodSource("invalidHeaders")
    void rejectsUnauthenticatedOrAmbiguousMetadata(String header, String value, boolean duplicate) throws Exception {
        var request = request();
        if (!duplicate) request.removeHeader(header);
        if (value != null) request.addHeader(header, value);
        assertDenied(request);
    }

    static Stream<Arguments> invalidHeaders() {
        return Stream.of(
                Arguments.of("X-ClearShelf-Web", null, false),
                Arguments.of("X-ClearShelf-Web", "b".repeat(64), false),
                Arguments.of("X-ClearShelf-Web", TOKEN, true),
                Arguments.of("X-ClearShelf-Protocol", "http", false),
                Arguments.of("X-ClearShelf-Protocol", "https", true),
                Arguments.of("X-ClearShelf-Client", null, false),
                Arguments.of("X-ClearShelf-Client", "fe80::1%eth0", false),
                Arguments.of("X-ClearShelf-Client", "192.0.2.1, 192.0.2.2", false),
                Arguments.of("X-ClearShelf-Client", "192.0.2.10", true),
                Arguments.of("Forwarded", "for=192.0.2.3", false),
                Arguments.of("X-Forwarded-For", "192.0.2.3", false),
                Arguments.of("X-Forwarded-Proto", "https", false));
    }

    @Test
    void authenticatesAWebHopAndSuppliesCanonicalServletMetadata() throws Exception {
        var request = request();
        var downstream = new AtomicReference<HttpServletRequest>();
        filter().doFilter(request, new MockHttpServletResponse(),
                (req, res) -> downstream.set((HttpServletRequest) req));
        var forwarded = downstream.get();
        assertNotNull(forwarded);
        assertEquals("192.0.2.10", forwarded.getRemoteAddr());
        assertEquals("https", forwarded.getScheme());
        assertTrue(forwarded.isSecure());
        assertEquals("catalogue.example", forwarded.getServerName());
        assertEquals(443, forwarded.getServerPort());
        assertEquals("https://catalogue.example/api/v1/auth/login", forwarded.getRequestURL().toString());
    }

    @Test
    void onlyLoopbackHealthMayBypassTheWebCredential() throws Exception {
        var health = new MockHttpServletRequest("GET", "/actuator/health");
        health.setRemoteAddr("127.0.0.1");
        var downstream = new AtomicReference<HttpServletRequest>();
        filter().doFilter(health, new MockHttpServletResponse(),
                (req, res) -> downstream.set((HttpServletRequest) req));
        assertSame(health, downstream.get());
        health.setRemoteAddr("192.0.2.4");
        assertDenied(health);
    }

    @Test
    void pathModeRejectsInvalidConfigurationAndRootModeKeepsLegacyNames() {
        var environment = new MockEnvironment().withProperty("APP_HOST", "catalogue.example");
        assertThrows(IllegalStateException.class, () -> new TrustedWebProxyFilter(environment));
        assertEquals("ACCESS_TOKEN", PublicCookieScope.access(environment));
        assertEquals("XSRF-TOKEN", PublicCookieScope.csrf(environment));
        environment.withProperty("app.public-cookie-path", "/clearshelf/");
        assertEquals("CLEARSHELF_ACCESS", PublicCookieScope.access(environment));
        assertEquals("CLEARSHELF_XSRF", PublicCookieScope.csrf(environment));
        environment.withProperty("app.public-cookie-path", "//other");
        assertThrows(IllegalStateException.class, () -> PublicCookieScope.path(environment));
    }

    private static MockHttpServletRequest request() {
        var request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        request.setRemoteAddr("192.0.2.4");
        request.addHeader("X-ClearShelf-Web", TOKEN);
        request.addHeader("X-ClearShelf-Protocol", "https");
        request.addHeader("X-ClearShelf-Client", "192.0.2.10");
        return request;
    }

    private static TrustedWebProxyFilter filter() {
        return new TrustedWebProxyFilter(new MockEnvironment().withProperty("APP_HOST", "catalogue.example")
                .withProperty("app.web-proxy-token", TOKEN));
    }

    private static void assertDenied(MockHttpServletRequest request) throws Exception {
        var response = new MockHttpServletResponse();
        filter().doFilter(request, response, (req, res) -> fail("Unauthenticated request reached application"));
        assertEquals(403, response.getStatus());
    }
}
