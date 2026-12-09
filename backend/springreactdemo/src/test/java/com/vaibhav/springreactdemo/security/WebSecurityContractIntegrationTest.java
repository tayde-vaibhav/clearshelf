package com.vaibhav.springreactdemo.security;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.vaibhav.springreactdemo.product.ProductService;
import com.vaibhav.springreactdemo.product.dto.ProductPageResponse;
import com.vaibhav.springreactdemo.product.dto.ProductResponse;
import com.vaibhav.springreactdemo.support.MongoContainerTestConfiguration;
import com.vaibhav.springreactdemo.user.User;
import com.vaibhav.springreactdemo.user.UserRepository;

import tools.jackson.databind.json.JsonMapper;

/** In-process HTTP contracts, not proof of browser behavior or ingress/container wire headers. */
@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@ActiveProfiles("test")
@Import(MongoContainerTestConfiguration.class)
class WebSecurityContractIntegrationTest {

    private static final String PRODUCTS = "/api/v1/products";
    private static final String LOGIN = "/api/v1/auth/login";
    private static final String PRODUCT_ID = "qa-web-product";
    private static final AtomicInteger CLIENT_ID = new AtomicInteger(1);
    private static final String SIGNING_KEY = UUID.randomUUID().toString() + UUID.randomUUID();

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JsonMapper json;
    @Autowired
    private Environment environment;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtEncoder jwtEncoder;
    @Autowired
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private UserRepository userRepository;
    @MockitoBean
    private ProductService productService;

    private String username;
    private String password;

    @DynamicPropertySource
    static void syntheticSigningKey(DynamicPropertyRegistry registry) {
        registry.add("app.security.jwt.secret", () -> SIGNING_KEY);
        // Deliberately do not override CORS, management, springdoc or Mongo properties.
    }

    @BeforeEach
    void syntheticFixtures() {
        username = "qa-web-" + UUID.randomUUID();
        password = UUID.randomUUID().toString();
        when(userRepository.findByUsername(username)).thenReturn(Optional.of(
                new User(username, passwordEncoder.encode(password), Set.of("ADMIN"))));
        ProductResponse product = new ProductResponse(PRODUCT_ID, "qa-web", "QA fixture", "QA",
                new BigDecimal("12.50"), 1, List.of("qa"), Map.of(), true, Instant.EPOCH, Instant.EPOCH, 0L);
        when(productService.create(any())).thenReturn(product);
        when(productService.update(eq(PRODUCT_ID), any())).thenReturn(product);
        when(productService.search(any(), any(), any(), any(), any()))
                .thenReturn(new ProductPageResponse(List.of(), 0, 20, 0, 0, true, true));
    }

    static Stream<Arguments> unsafeRequests() {
        return Stream.of("create", "update", "delete", "login", "logout")
                .flatMap(endpoint -> Stream.of("missing-cookie", "missing-header", "wrong-header",
                        "duplicate-cookie", "matching").map(variant -> Arguments.of(endpoint, variant)));
    }

    @ParameterizedTest
    @MethodSource("unsafeRequests")
    void unsafeEndpointsRequireMatchingCsrfMaterial(String endpoint, String variant) throws Exception {
        String path = switch (endpoint) {
            case "create" -> PRODUCTS;
            case "update", "delete" -> PRODUCTS + "/" + PRODUCT_ID;
            case "login" -> LOGIN;
            case "logout" -> "/api/v1/auth/logout";
            default -> throw new IllegalArgumentException("Unknown test endpoint");
        };
        HttpMethod method = switch (endpoint) {
            case "update" -> HttpMethod.PUT;
            case "delete" -> HttpMethod.DELETE;
            default -> HttpMethod.POST;
        };
        Csrf csrf = csrf();
        MockHttpServletRequestBuilder request = request(method, path).cookie(adminCookie());
        int client = CLIENT_ID.getAndIncrement();
        request.with(servletRequest -> {
            servletRequest.setRemoteAddr("192.0.2." + client);
            return servletRequest;
        });
        if (!"missing-cookie".equals(variant)) {
            request.cookie(csrf.cookie());
        }
        if ("duplicate-cookie".equals(variant)) {
            request.cookie(new Cookie("XSRF-TOKEN", csrf.token()));
        }
        if (!"missing-header".equals(variant)) {
            request.header("X-XSRF-TOKEN", "wrong-header".equals(variant)
                    ? UUID.randomUUID().toString() : csrf.token());
        }
        if ("login".equals(endpoint)) {
            request.contentType(MediaType.APPLICATION_JSON).content(loginBody());
        } else if ("create".equals(endpoint) || "update".equals(endpoint)) {
            request.contentType(MediaType.APPLICATION_JSON).content(productBody("update".equals(endpoint)));
        }
        boolean matching = "matching".equals(variant);
        int expected = matching ? switch (endpoint) {
            case "create" -> 201;
            case "delete", "logout" -> 204;
            default -> 200;
        } : 403;
        MvcResult result = mockMvc.perform(request).andExpect(status().is(expected)).andReturn();
        if (!matching) {
            assertProblem(result, 403, "Access denied", "urn:problem:access-denied",
                    "You do not have permission to access this resource.", path);
            assertTrue(result.getResponse().getCookie(CookieBearerTokenResolver.COOKIE_NAME) == null,
                    "CSRF rejection must not issue or clear an access cookie");
            verifyNoInteractions(productService, userRepository);
            return;
        }
        switch (endpoint) {
            case "create" -> verify(productService).create(any());
            case "update" -> verify(productService).update(eq(PRODUCT_ID), any());
            case "delete" -> verify(productService).delete(PRODUCT_ID);
            case "login" -> {
                verify(userRepository).findByUsername(username);
                assertNotNull(result.getResponse().getCookie(CookieBearerTokenResolver.COOKIE_NAME),
                        "Matching CSRF must let login issue its cookie");
                verifyNoInteractions(productService);
            }
            case "logout" -> {
                Cookie cleared = result.getResponse().getCookie(CookieBearerTokenResolver.COOKIE_NAME);
                assertNotNull(cleared, "Matching CSRF must let logout clear its cookie");
                assertTrue(cleared.getMaxAge() == 0 && cleared.getValue().isEmpty(), "Logout must clear access");
                verifyNoInteractions(productService);
            }
            default -> throw new IllegalArgumentException("Unknown test endpoint");
        }
        if (!"login".equals(endpoint)) {
            verifyNoInteractions(userRepository);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://localhost:5173", "http://127.0.0.1:5173"})
    void configuredDevelopmentOriginsHaveExactCredentialedPreflights(String origin) throws Exception {
        // Origin headers are input values only: neither host is contacted by MockMvc.
        MvcResult preflight = mockMvc.perform(options(PRODUCTS).header(HttpHeaders.ORIGIN, origin)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Content-Type, X-XSRF-TOKEN"))
                .andExpect(status().isOk()).andReturn();
        assertTrue(Objects.equals(origin, preflight.getResponse().getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)),
                "Preflight must allow exactly the configured origin, never a wildcard");
        assertTrue("true".equals(preflight.getResponse().getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS)),
                "Allowed preflight must support credentials");
        assertTrue(commaSeparated(preflight, HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS)
                .equals(Set.of("get", "post", "put", "delete", "options")), "Preflight methods must stay allowlisted");
        assertTrue(commaSeparated(preflight, HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS)
                .equals(Set.of("content-type", "x-xsrf-token")), "Preflight headers must stay allowlisted");
        assertTrue("3600".equals(preflight.getResponse().getHeader(HttpHeaders.ACCESS_CONTROL_MAX_AGE)),
                "Preflight max age must match configuration");
        verifyNoInteractions(productService, userRepository);

        MvcResult actual = mockMvc.perform(get(PRODUCTS).header(HttpHeaders.ORIGIN, origin).cookie(adminCookie()))
                .andExpect(status().isOk()).andReturn();
        assertTrue(Objects.equals(origin, actual.getResponse().getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)),
                "Credentialed actual request must retain the exact allowed origin");
        assertTrue("true".equals(actual.getResponse().getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS)),
                "Credentialed actual request must remain allowed");
        assertTrue(commaSeparated(actual, HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS).equals(Set.of("location")),
                "Only the configured response header may be exposed");
        verify(productService).search(any(), any(), any(), any(), any());
        verifyNoInteractions(userRepository);
    }

    @ParameterizedTest
    @ValueSource(strings = {"origin", "method", "header"})
    void disallowedOriginMethodOrHeaderFailsCors(String variant) throws Exception {
        MvcResult result = mockMvc.perform(options(PRODUCTS)
                .header(HttpHeaders.ORIGIN, "origin".equals(variant) ? "http://evil.example" : "http://localhost:5173")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "method".equals(variant) ? "PATCH" : "POST")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "header".equals(variant)
                        ? "X-Unapproved" : "Content-Type, X-XSRF-TOKEN"))
                .andExpect(status().isForbidden()).andReturn();
        // CORS keeps its existing filter response contract; it is not a controller ProblemDetail.
        assertTrue(result.getResponse().getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN) == null,
                "Rejected preflight must not receive an allow-origin header");
        assertTrue(result.getResponse().getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS) == null,
                "Rejected preflight must not receive credential permission");
        verifyNoInteractions(productService, userRepository);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void securityHeadersProtectAuthenticatedAndErrorResponses(boolean secure) throws Exception {
        MvcResult authenticated = mockMvc.perform(get(PRODUCTS).secure(secure).cookie(adminCookie()))
                .andExpect(status().isOk()).andReturn();
        assertSecurityHeaders(authenticated, secure);
        MvcResult anonymous = mockMvc.perform(get(PRODUCTS).secure(secure))
                .andExpect(status().isUnauthorized()).andReturn();
        assertProblem(anonymous, 401, "Authentication required", "urn:problem:authentication-required",
                "Authentication failed or is required to access this resource.", PRODUCTS);
        assertSecurityHeaders(anonymous, secure);
        verify(productService).search(any(), any(), any(), any(), any());
        verifyNoInteractions(userRepository);
    }

    @Test
    void healthIsPublicAndShowsOnlyStatus() throws Exception {
        MvcResult result = mockMvc.perform(get("/actuator/health")).andExpect(status().isOk()).andReturn();
        Map<?, ?> body = responseBody(result);
        assertTrue(body.equals(Map.of("status", "UP")),
                () -> "Anonymous health must expose only UP, without components or details; "
                        + sanitizedHealthSummary(body));
        verifyNoInteractions(productService, userRepository);
    }

    private static String sanitizedHealthSummary(Map<?, ?> body) {
        // Never include arbitrary keys, nested values, response text or runtime class names.
        List<String> knownKeys = List.of("status", "groups", "components", "details");
        List<String> present = knownKeys.stream().filter(body::containsKey).toList();
        long otherKeys = body.keySet().stream().filter(key -> !knownKeys.contains(key)).count();
        Object status = body.get("status");
        String safeStatus = status instanceof String value
                && Set.of("UP", "DOWN", "OUT_OF_SERVICE", "UNKNOWN").contains(value) ? (String) status : "UNRECOGNIZED";
        String shape = status == null ? "missing-or-null" : status instanceof String ? "string"
                : status instanceof Map<?, ?> ? "object" : status instanceof List<?> ? "array" : "other";
        return "knownKeys=" + present + "; otherKeyCount=" + Math.min(otherKeys, 100)
                + "; status=" + safeStatus + "; statusShape=" + shape;
    }

    @Test
    void managementAndDocsPropertiesRemainRestricted() {
        String[] exposed = environment.getProperty("management.endpoints.web.exposure.include", String[].class);
        assertTrue(exposed != null && Set.copyOf(Arrays.asList(exposed)).equals(Set.of("health")),
                "Only the health actuator endpoint may be exposed");
        assertTrue("never".equals(environment.getProperty("management.endpoint.health.show-details")),
                "Health details must stay hidden");
        assertTrue("never".equals(environment.getProperty("management.endpoint.health.show-components")),
                "Health components must stay hidden");
        assertTrue(Boolean.FALSE.equals(environment.getProperty("springdoc.api-docs.enabled", Boolean.class)),
                "OpenAPI must be disabled under the test profile");
        assertTrue(Boolean.FALSE.equals(environment.getProperty("springdoc.swagger-ui.enabled", Boolean.class)),
                "Swagger UI must be disabled under the test profile");
        verifyNoInteractions(productService, userRepository);
    }

    @Test
    void unexpectedServiceFailureHasSanitizedHttpProblem() throws Exception {
        String marker = "qa-internal-" + UUID.randomUUID();
        when(productService.search(any(), any(), any(), any(), any())).thenThrow(new IllegalStateException(marker));
        MvcResult result = mockMvc.perform(get(PRODUCTS).cookie(adminCookie()))
                .andExpect(status().isInternalServerError()).andReturn();
        assertProblem(result, 500, "Internal server error", "urn:problem:internal-server-error",
                "An unexpected error occurred.", PRODUCTS);
        String response = result.getResponse().getContentAsString();
        assertFalse(response.contains(marker) || response.contains("IllegalStateException")
                || response.contains("com.vaibhav") || response.contains("java.lang"),
                "Unexpected-error response must not disclose internal markers, classes or stack traces");
        assertSecurityHeaders(result, false);
        verify(productService).search(any(), any(), any(), any(), any());
        verifyNoInteractions(userRepository);
    }

    @Test
    void issuedCookieLifetimeMatchesJwtAndProfilePolicy() throws Exception {
        Csrf csrf = csrf();
        MvcResult result = mockMvc.perform(post(LOGIN).cookie(csrf.cookie())
                .header("X-XSRF-TOKEN", csrf.token()).contentType(MediaType.APPLICATION_JSON).content(loginBody())
                .with(servletRequest -> {
                    servletRequest.setRemoteAddr("192.0.2." + CLIENT_ID.getAndIncrement());
                    return servletRequest;
                })).andExpect(status().isOk()).andReturn();
        Cookie access = result.getResponse().getCookie(CookieBearerTokenResolver.COOKIE_NAME);
        assertNotNull(access, "Real login must issue an access cookie");
        assertTrue(access.isHttpOnly() && access.getSecure() && "/".equals(access.getPath())
                && "Lax".equals(access.getAttribute("SameSite")), "Test-profile access cookie must retain all flags");
        Jwt jwt;
        try {
            jwt = jwtDecoder.decode(access.getValue());
        } catch (RuntimeException ignored) {
            throw new AssertionError("Issued access cookie must contain a valid signed JWT");
        }
        assertNotNull(jwt.getIssuedAt(), "JWT must have an issued-at time");
        assertNotNull(jwt.getExpiresAt(), "JWT must have an expiry time");
        Long configured = environment.getProperty("app.security.jwt.expiry-seconds", Long.class);
        long lifetime = Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt()).getSeconds();
        assertTrue(configured != null && lifetime == configured && lifetime == access.getMaxAge(),
                "JWT lifetime, configured expiry and cookie Max-Age must agree");
        Map<?, ?> body = responseBody(result);
        assertTrue(body.keySet().equals(Set.of("username", "roles"))
                && Objects.equals(body.get("username"), username)
                && Objects.equals(body.get("roles"), List.of("ADMIN")), "Login must return identity only");
        assertFalse(result.getResponse().getContentAsString().contains(access.getValue()),
                "Login JSON must not expose the JWT");
        verify(userRepository).findByUsername(username);
        verifyNoInteractions(productService);
    }

    private void assertSecurityHeaders(MvcResult result, boolean secure) {
        var response = result.getResponse();
        assertTrue("nosniff".equals(response.getHeader("X-Content-Type-Options")), "nosniff must be present");
        assertTrue("DENY".equals(response.getHeader("X-Frame-Options")), "Framing must be denied");
        assertTrue(commaSeparated(result, HttpHeaders.CACHE_CONTROL)
                .equals(Set.of("no-cache", "no-store", "max-age=0", "must-revalidate")), "Responses must not be cached");
        assertTrue("no-cache".equals(response.getHeader(HttpHeaders.PRAGMA)), "Pragma must disable caching");
        assertTrue("0".equals(response.getHeader(HttpHeaders.EXPIRES)), "Expires must disable caching");
        assertTrue(response.getHeader("Server") == null && response.getHeader("X-Powered-By") == null,
                "Application responses must not disclose server version headers");
        String hsts = response.getHeader("Strict-Transport-Security");
        assertTrue(secure ? hsts != null && "max-age=31536000;includeSubDomains".equals(hsts.replace(" ", ""))
                : hsts == null, "HSTS must be emitted only for secure requests, with the default policy");
    }

    private static Set<String> commaSeparated(MvcResult result, String header) {
        String value = result.getResponse().getHeader(header);
        return value == null ? Set.of() : Arrays.stream(value.split(","))
                .map(part -> Objects.requireNonNull(part).trim())
                .map(part -> part.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
    }

    private Cookie adminCookie() {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("spring-react-demo").subject(username)
                .issuedAt(now).expiresAt(now.plusSeconds(300)).claim("roles", List.of("ADMIN")).build();
        String opaque = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        return new Cookie(CookieBearerTokenResolver.COOKIE_NAME, opaque);
    }

    private Csrf csrf() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/auth/csrf")).andExpect(status().isOk()).andReturn();
        Cookie cookie = result.getResponse().getCookie("XSRF-TOKEN");
        assertNotNull(cookie, "CSRF bootstrap must set its cookie");
        Object value = responseBody(result).get("token");
        assertTrue(value instanceof String && !((String) value).isBlank()
                && Objects.equals(cookie.getValue(), value), "CSRF bootstrap pair must match");
        assertTrue(!cookie.isHttpOnly() && cookie.getSecure() && "/".equals(cookie.getPath())
                && "Lax".equals(cookie.getAttribute("SameSite")), "Test CSRF cookie must remain JS-readable and secure");
        return new Csrf(cookie, (String) value);
    }

    private String loginBody() {
        return json.writeValueAsString(Map.of("username", username, "password", password));
    }

    private String productBody(boolean update) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", "qa-web");
        body.put("description", "QA fixture");
        body.put("category", "QA");
        body.put("price", new BigDecimal("12.50"));
        body.put("stock", 1);
        body.put("tags", List.of("qa"));
        body.put("specs", Map.of());
        body.put("active", true);
        if (update) {
            body.put("version", 0);
        }
        return json.writeValueAsString(body);
    }

    private Map<?, ?> responseBody(MvcResult result) throws Exception {
        try {
            return json.readValue(result.getResponse().getContentAsString(), Map.class);
        } catch (RuntimeException ignored) {
            throw new AssertionError("Response must contain a JSON object");
        }
    }

    private void assertProblem(MvcResult result, int expectedStatus, String title, String type,
            String detail, String instance) throws Exception {
        content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON).match(result);
        assertTrue(responseBody(result).equals(Map.of("type", type, "title", title, "status", expectedStatus,
                "detail", detail, "instance", instance)), "ProblemDetail must retain its exact sanitized contract");
        assertFalse(result.getResponse().getContentAsString().contains(password), "Errors must not echo credentials");
    }

    private record Csrf(Cookie cookie, String token) {
        @Override
        public String toString() {
            return "Csrf[redacted]";
        }
    }
}
