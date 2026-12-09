package com.vaibhav.springreactdemo.security;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.vaibhav.springreactdemo.product.ProductService;
import com.vaibhav.springreactdemo.product.dto.ProductPageResponse;
import com.vaibhav.springreactdemo.support.MongoContainerTestConfiguration;
import com.vaibhav.springreactdemo.user.User;
import com.vaibhav.springreactdemo.user.UserRepository;

import tools.jackson.databind.json.JsonMapper;

/** Real authentication/filter chain; only persistence and product business logic are mocked. */
@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@ActiveProfiles("test")
@Import(MongoContainerTestConfiguration.class)
class AuthAbuseSecurityIntegrationTest {

    private static final AtomicInteger CLIENT_ID = new AtomicInteger(1);
    private static final String SIGNING_KEY = UUID.randomUUID().toString() + UUID.randomUUID();
    private static final String LOGIN = "/api/v1/auth/login";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JsonMapper json;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtEncoder jwtEncoder;

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private ProductService productService;

    private String username;
    private String password;

    @DynamicPropertySource
    static void syntheticSigningKey(DynamicPropertyRegistry registry) {
        registry.add("app.security.jwt.secret", () -> SIGNING_KEY);
    }

    @BeforeEach
    void setUpSyntheticUser() {
        username = "qa-auth-" + UUID.randomUUID();
        password = UUID.randomUUID().toString();
        when(userRepository.findByUsername(username)).thenReturn(Optional.of(
                new User(username, passwordEncoder.encode(password), Set.of("ADMIN"))));
    }

    @Test
    void unsignedJwtIsRejectedBeforeProductService() throws Exception {
        Instant now = Instant.now();
        String unsigned = base64Json(Map.of("alg", "none", "typ", "JWT")) + "."
                + base64Json(Map.of("iss", "spring-react-demo", "sub", username,
                        "iat", now.getEpochSecond(), "exp", now.plusSeconds(300).getEpochSecond(),
                        "roles", List.of("ADMIN"))) + ".";
        MvcResult rejected = mockMvc.perform(get("/api/v1/products").cookie(accessCookie(unsigned)))
                .andExpect(status().isUnauthorized()).andReturn();
        assertUnauthorized(rejected, "/api/v1/products");
        verifyNoInteractions(productService, userRepository);

        // A valid signed ADMIN token must reach the same endpoint: rejection is not blanket denial.
        when(productService.search(any(), any(), any(), any(), any()))
                .thenReturn(new ProductPageResponse(List.of(), 0, 20, 0, 0, true, true));
        mockMvc.perform(get("/api/v1/products").cookie(accessCookie(signedToken(false))))
                .andExpect(status().isOk());
        verify(productService).search(any(), any(), any(), any(), any());
        verifyNoInteractions(userRepository);
    }

    @ParameterizedTest
    @ValueSource(strings = {"expired", "tampered"})
    void staleSignedCookieAllowsCsrfAndLoginButStillRequiresCsrf(String variant) throws Exception {
        String opaque = signedToken("expired".equals(variant));
        if ("tampered".equals(variant)) {
            int signature = opaque.lastIndexOf('.') + 1;
            opaque = opaque.substring(0, signature) + (opaque.charAt(signature) == 'A' ? 'B' : 'A')
                    + opaque.substring(signature + 1);
        }
        Cookie stale = accessCookie(opaque);
        MvcResult rejected = mockMvc.perform(get("/api/v1/products").cookie(stale))
                .andExpect(status().isUnauthorized()).andReturn();
        assertUnauthorized(rejected, "/api/v1/products");

        Csrf csrf = csrf(stale);
        RequestPostProcessor peer = peer();
        String body = loginBody(password);
        MvcResult missing = mockMvc.perform(post(LOGIN).with(peer).cookie(stale)
                .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden()).andReturn();
        assertForbidden(missing);
        MvcResult wrong = mockMvc.perform(post(LOGIN).with(peer).cookie(stale, csrf.cookie())
                .header("X-XSRF-TOKEN", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden()).andReturn();
        assertForbidden(wrong);
        verifyNoInteractions(userRepository, productService);

        MvcResult login = mockMvc.perform(loginRequest(body, csrf, peer).cookie(stale))
                .andExpect(status().isOk()).andReturn();
        Cookie fresh = login.getResponse().getCookie(CookieBearerTokenResolver.COOKIE_NAME);
        assertNotNull(fresh, "Successful login must issue an access cookie");
        assertTrue(fresh.getValue() != null && !fresh.getValue().isBlank(), "Access cookie must be populated");
        assertIdentity(login);
        MvcResult me = mockMvc.perform(get("/api/v1/auth/me").cookie(fresh))
                .andExpect(status().isOk()).andReturn();
        assertIdentity(me);
        verify(userRepository).findByUsername(username);
        verifyNoInteractions(productService);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void loginThrottlesTheSixthAttemptForOnePeer(boolean spoofForwardingHeaders) throws Exception {
        Csrf csrf = csrf();
        RequestPostProcessor samePeer = peer();
        String wrongPassword = UUID.randomUUID().toString();
        String body = loginBody(wrongPassword);
        for (int attempt = 1; attempt <= 6; attempt++) {
            MockHttpServletRequestBuilder request = loginRequest(body, csrf, samePeer);
            if (spoofForwardingHeaders) {
                request.header("X-Forwarded-For", "203.0.113." + attempt)
                        .header("X-Real-IP", "203.0.113." + attempt)
                        .header("Forwarded", "for=203.0.113." + attempt);
            }
            int expected = attempt <= 5 ? 401 : 429;
            MvcResult result = mockMvc.perform(request).andExpect(status().is(expected)).andReturn();
            if (expected == 401) {
                assertUnauthorized(result, LOGIN);
            } else {
                assertProblem(result, 429, "Too many login attempts", "urn:problem:too-many-login-attempts",
                        "Please wait before trying to log in again.", LOGIN);
            }
            assertNoAccessCookie(result);
            assertNoSubmittedValues(result, username, password, wrongPassword);
        }
        verify(userRepository, times(5)).findByUsername(username);

        MvcResult independent = mockMvc.perform(loginRequest(body, csrf, peer()))
                .andExpect(status().isUnauthorized()).andReturn();
        assertUnauthorized(independent, LOGIN);
        assertNoAccessCookie(independent);
        verify(userRepository, times(6)).findByUsername(username);
        verifyNoInteractions(productService);
    }

    @Test
    void successfulLoginsDoNotConsumeTheFailureBudget() throws Exception {
        Csrf csrf = csrf();
        RequestPostProcessor samePeer = peer();
        String body = loginBody(password);

        for (int attempt = 0; attempt < 6; attempt++) {
            mockMvc.perform(loginRequest(body, csrf, samePeer))
                    .andExpect(status().isOk());
        }

        verify(userRepository, times(6)).findByUsername(username);
        verifyNoInteractions(productService);
    }

    @Test
    void unknownUserAndWrongPasswordReturnIdenticalProblems() throws Exception {
        Csrf csrf = csrf();
        String unknown = "qa-unknown-" + UUID.randomUUID();
        String wrongPassword = UUID.randomUUID().toString();
        when(userRepository.findByUsername(unknown)).thenReturn(Optional.empty());
        String unknownBody = json.writeValueAsString(Map.of("username", unknown, "password", wrongPassword));
        MvcResult unknownResult = mockMvc.perform(loginRequest(unknownBody, csrf, peer()))
                .andExpect(status().isUnauthorized()).andReturn();
        MvcResult wrongResult = mockMvc.perform(loginRequest(loginBody(wrongPassword), csrf, peer()))
                .andExpect(status().isUnauthorized()).andReturn();
        Map<?, ?> unknownProblem = assertUnauthorized(unknownResult, LOGIN);
        Map<?, ?> wrongProblem = assertUnauthorized(wrongResult, LOGIN);
        assertTrue(unknownProblem.equals(wrongProblem), "Credential failures must have identical public problems");
        for (MvcResult result : List.of(unknownResult, wrongResult)) {
            assertNoAccessCookie(result);
            assertNoSubmittedValues(result, unknown, username, password, wrongPassword);
        }
        verify(userRepository).findByUsername(unknown);
        verify(userRepository).findByUsername(username);
        verifyNoInteractions(productService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"username-operator", "password-operator", "roles", "id"})
    void operatorObjectsAndUnknownFieldsInLoginAreRejectedBeforeAuthentication(String variant) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("username", username);
        body.put("password", password);
        switch (variant) {
            case "username-operator" -> body.put("username", Map.of("$ne", ""));
            case "password-operator" -> body.put("password", Map.of("$ne", ""));
            case "roles" -> body.put("roles", List.of("ADMIN"));
            case "id" -> body.put("id", "qa-client-selected");
            default -> throw new IllegalArgumentException("Unknown test variant");
        }
        MvcResult result = mockMvc.perform(loginRequest(json.writeValueAsString(body), csrf(), peer()))
                .andExpect(status().isBadRequest()).andReturn();
        assertProblem(result, 400, "Invalid request body", "urn:problem:invalid-request-body",
                "The request body is missing or is not valid JSON.", LOGIN);
        assertNoAccessCookie(result);
        assertNoSubmittedValues(result, username, password);
        verifyNoInteractions(userRepository, productService);
    }

    private MockHttpServletRequestBuilder loginRequest(String body, Csrf csrf, RequestPostProcessor peer) {
        return post(LOGIN).with(peer).cookie(csrf.cookie()).header("X-XSRF-TOKEN", csrf.token())
                .contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private String loginBody(String submittedPassword) {
        return json.writeValueAsString(Map.of("username", username, "password", submittedPassword));
    }

    private Csrf csrf(Cookie... access) throws Exception {
        MockHttpServletRequestBuilder request = get("/api/v1/auth/csrf");
        if (access.length > 0) {
            request.cookie(access);
        }
        MvcResult result = mockMvc.perform(request).andExpect(status().isOk()).andReturn();
        Cookie cookie = result.getResponse().getCookie("XSRF-TOKEN");
        assertNotNull(cookie, "CSRF bootstrap must issue its cookie");
        Object value = responseBody(result).get("token");
        assertTrue(value instanceof String, "CSRF bootstrap must return an opaque string");
        String opaque = (String) value;
        assertTrue(opaque != null && !opaque.isBlank() && Objects.equals(cookie.getValue(), opaque),
                "CSRF bootstrap must return a matching nonblank cookie/header pair");
        assertNoAccessCookie(result);
        return new Csrf(cookie, opaque);
    }

    private String signedToken(boolean expired) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("spring-react-demo").subject(username)
                .issuedAt(now.minusSeconds(900)).expiresAt(now.plusSeconds(expired ? -300 : 300))
                .claim("roles", List.of("ADMIN")).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    private String base64Json(Map<String, ?> value) {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(json.writeValueAsString(value).getBytes(StandardCharsets.UTF_8));
    }

    private static Cookie accessCookie(String opaque) {
        return new Cookie(CookieBearerTokenResolver.COOKIE_NAME, opaque);
    }

    private static RequestPostProcessor peer() {
        String address = "198.51.100." + CLIENT_ID.getAndIncrement();
        return request -> {
            request.setRemoteAddr(address);
            return request;
        };
    }

    private Map<?, ?> assertUnauthorized(MvcResult result, String instance) throws Exception {
        return assertProblem(result, 401, "Authentication required", "urn:problem:authentication-required",
                "Authentication failed or is required to access this resource.", instance);
    }

    private void assertForbidden(MvcResult result) throws Exception {
        assertProblem(result, 403, "Access denied", "urn:problem:access-denied",
                "You do not have permission to access this resource.", LOGIN);
        assertNoAccessCookie(result);
        assertNoSubmittedValues(result, username, password);
    }

    private Map<?, ?> assertProblem(MvcResult result, int expectedStatus, String title, String type,
            String detail, String instance) throws Exception {
        content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON).match(result);
        Map<?, ?> body = responseBody(result);
        // Boolean assertions deliberately avoid rendering a possibly sensitive response on failure.
        assertTrue(body.keySet().equals(Set.of("type", "title", "status", "detail", "instance")),
                "ProblemDetail must contain only its declared public fields");
        assertTrue(Objects.equals(body.get("type"), type), "ProblemDetail type must match its exact contract");
        assertTrue(Objects.equals(body.get("title"), title), "ProblemDetail title must match its exact contract");
        assertTrue(Objects.equals(body.get("status"), expectedStatus), "ProblemDetail status must match");
        assertTrue(Objects.equals(body.get("detail"), detail), "ProblemDetail detail must be sanitized");
        assertTrue(Objects.equals(body.get("instance"), instance), "ProblemDetail instance must match");
        return body;
    }

    private void assertIdentity(MvcResult result) throws Exception {
        Map<?, ?> body = responseBody(result);
        assertTrue(body.keySet().equals(Set.of("username", "roles")), "Identity must not expose a token");
        assertTrue(Objects.equals(body.get("username"), username), "Identity must match the authenticated user");
        assertTrue(Objects.equals(body.get("roles"), List.of("ADMIN")), "Identity must retain its ADMIN role");
        assertFalse(result.getResponse().getContentAsString().contains(password), "Identity must not echo credentials");
    }

    private static void assertNoAccessCookie(MvcResult result) {
        assertTrue(result.getResponse().getCookie(CookieBearerTokenResolver.COOKIE_NAME) == null,
                "Rejected or bootstrap requests must not mint an access cookie");
    }

    private Map<?, ?> responseBody(MvcResult result) throws Exception {
        try {
            return json.readValue(result.getResponse().getContentAsString(), Map.class);
        } catch (RuntimeException ignored) {
            // A parser exception can include response fragments; never attach it to the failure.
            throw new AssertionError("Response must contain a JSON object");
        }
    }

    private static void assertNoSubmittedValues(MvcResult result, String... submitted) throws Exception {
        String response = result.getResponse().getContentAsString();
        for (String value : submitted) {
            assertFalse(response.contains(value), "Error response must not echo submitted credentials");
        }
    }

    // Keep opaque values in memory only; do not log this carrier or request/response objects.
    private record Csrf(Cookie cookie, String token) {
        @Override
        public String toString() {
            return "Csrf[redacted]";
        }
    }
}
