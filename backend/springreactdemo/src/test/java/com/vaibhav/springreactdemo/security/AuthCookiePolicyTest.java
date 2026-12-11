package com.vaibhav.springreactdemo.security;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.net.HttpCookie;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/** Docker-free construction checks. Does not claim browser cookie enforcement. */
class AuthCookiePolicyTest {

    @ParameterizedTest
    @ValueSource(strings = {"dev", "test", "production", "demo", "default"})
    void accessAndLogoutCookiesRetainProfilePolicy(String profile) {
        MockEnvironment environment = environment(profile);
        AuthService service = mock(AuthService.class);
        String username = "qa-cookie-" + UUID.randomUUID();
        String opaque = UUID.randomUUID().toString();
        when(service.login(any(LoginRequest.class), anyString())).thenReturn(
                new AuthService.LoginResult(opaque, new AuthUserResponse(username, List.of("ADMIN"))));
        AuthController controller = new AuthController(service, environment, 900);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("192.0.2.200");
        var login = controller.login(new LoginRequest(username, UUID.randomUUID().toString()), request);
        assertTrue(login.getStatusCode().value() == 200, "Login must succeed");
        String header = login.getHeaders().getFirst(HttpHeaders.SET_COOKIE);
        HttpCookie access = cookie(header);
        assertPolicy(access, header, !"dev".equals(profile), true);
        assertTrue(access.getMaxAge() == 900 && Objects.equals(access.getValue(), opaque),
                "Access cookie must retain the opaque token and configured lifetime");
        assertTrue(login.getBody() != null && Objects.equals(login.getBody().username(), username)
                && login.getBody().roles().equals(List.of("ADMIN")), "Login body must remain identity-only");

        var logout = controller.logout();
        assertTrue(logout.getStatusCode().value() == 204 && logout.getBody() == null, "Logout must have no content");
        String clearedHeader = logout.getHeaders().getFirst(HttpHeaders.SET_COOKIE);
        HttpCookie cleared = cookie(clearedHeader);
        assertPolicy(cleared, clearedHeader, !"dev".equals(profile), true);
        assertTrue(cleared.getMaxAge() == 0 && cleared.getValue().isEmpty(),
                "Logout must expire the access cookie, retaining its name, path and flags");
    }

    @ParameterizedTest
    @ValueSource(strings = {"dev", "test", "production", "demo", "default"})
    void csrfCookieRemainsReadableWithProfileAppropriateSecureFlag(String profile) {
        var repository = new SecurityConfiguration().csrfTokenRepository(environment(profile));
        var request = new MockHttpServletRequest();
        var response = new MockHttpServletResponse();
        var csrf = repository.generateToken(request);
        repository.saveToken(csrf, request, response);
        assertNotNull(response.getHeader(HttpHeaders.SET_COOKIE), "Expected a Set-Cookie header");
        assertTrue(response.getCookies().length == 1, "Expected exactly one saved CSRF cookie");
        // This mock renders SameSite only for MockCookie, not a standard Servlet Cookie.
        // Inspect the retained attribute instead; access/logout header assertions remain unchanged.
        var cookie = response.getCookie("XSRF-TOKEN");
        assertNotNull(cookie, "CSRF repository must save its cookie");
        assertTrue("XSRF-TOKEN".equals(cookie.getName()), "CSRF cookie must retain its expected name");
        assertTrue(!cookie.isHttpOnly(), "The SPA must be able to read its CSRF cookie");
        assertTrue(cookie.getSecure() == !"dev".equals(profile), "Only dev may omit Secure");
        assertTrue("/".equals(cookie.getPath()), "CSRF path must remain root");
        assertTrue("Lax".equals(cookie.getAttribute("SameSite")), "CSRF SameSite must remain Lax");
        assertTrue(Objects.equals(cookie.getValue(), csrf.getToken()) && !cookie.getValue().isBlank(),
                "CSRF cookie must contain the generated token");
    }

    @Test
    void pathModeClearsTheSameHostOnlyCookieItIssues() {
        var environment = environment("demo").withProperty("app.public-cookie-path", "/clearshelf/");
        var service = mock(AuthService.class);
        when(service.login(any(LoginRequest.class), anyString())).thenReturn(
                new AuthService.LoginResult(UUID.randomUUID().toString(), new AuthUserResponse("demo", List.of("USER"))));
        var controller = new AuthController(service, environment, 900);
        var request = new MockHttpServletRequest();
        var login = controller.login(new LoginRequest("demo", UUID.randomUUID().toString()), request);
        var issued = cookie(login.getHeaders().getFirst(HttpHeaders.SET_COOKIE));
        var cleared = cookie(controller.logout().getHeaders().getFirst(HttpHeaders.SET_COOKIE));
        assertTrue("CLEARSHELF_ACCESS".equals(issued.getName()) && issued.getName().equals(cleared.getName()));
        assertTrue("/clearshelf/".equals(issued.getPath()) && issued.getPath().equals(cleared.getPath()));
        assertTrue(cleared.getMaxAge() == 0 && cleared.getSecure() && cleared.isHttpOnly());
        assertTrue(issued.getDomain() == null && cleared.getDomain() == null);
    }

    @Test
    void demoLoginUsesServletPeerRatherThanForwardingHeaders() {
        var service = mock(AuthService.class);
        var login = new LoginRequest("demo", UUID.randomUUID().toString());
        when(service.login(login, "192.0.2.200")).thenReturn(new AuthService.LoginResult(
                UUID.randomUUID().toString(), new AuthUserResponse("demo", List.of("USER"))));
        var request = new MockHttpServletRequest();
        request.setRemoteAddr("192.0.2.200");
        request.addHeader("Forwarded", "for=198.51.100.11;proto=http");
        request.addHeader("X-Forwarded-For", "198.51.100.12");
        request.addHeader("X-Forwarded-Proto", "http");

        var controller = new AuthController(service, environment("demo"), 900);
        var response = controller.login(login, request);
        assertTrue(cookie(response.getHeaders().getFirst(HttpHeaders.SET_COOKIE)).getSecure());
        org.mockito.Mockito.verify(service).login(login, "192.0.2.200");
    }

    private static MockEnvironment environment(String profile) {
        var environment = new MockEnvironment();
        if (!"default".equals(profile)) {
            environment.setActiveProfiles(profile);
        }
        return environment;
    }

    private static HttpCookie cookie(String header) {
        assertNotNull(header, "Expected a Set-Cookie header");
        try {
            List<HttpCookie> cookies = HttpCookie.parse(header);
            assertTrue(cookies.size() == 1, "Expected exactly one cookie");
            return cookies.getFirst();
        } catch (IllegalArgumentException ignored) {
            // Parser exceptions can echo the raw cookie header; never include their cause.
            throw new AssertionError("Set-Cookie must be well formed");
        }
    }

    private static void assertPolicy(HttpCookie cookie, String header, boolean secure, boolean httpOnly) {
        assertTrue(CookieBearerTokenResolver.COOKIE_NAME.equals(cookie.getName()), "Access cookie name must match");
        assertTrue(cookie.isHttpOnly() == httpOnly, "Access cookie must remain HttpOnly");
        assertTrue(cookie.getSecure() == secure, "Access cookie must be Secure outside dev");
        assertTrue("/".equals(cookie.getPath()) && sameSiteLax(header), "Access cookie scope must remain root/Lax");
    }

    private static boolean sameSiteLax(String header) {
        return Arrays.stream(header.split(";")).map(part -> Objects.requireNonNull(part).trim())
                .anyMatch("SameSite=Lax"::equals);
    }
}
