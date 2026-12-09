package com.vaibhav.springreactdemo.product;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.vaibhav.springreactdemo.security.CookieBearerTokenResolver;
import com.vaibhav.springreactdemo.support.MongoContainerTestConfiguration;
import com.vaibhav.springreactdemo.support.MongoTestIsolationInitializer;

import tools.jackson.databind.json.JsonMapper;

/** Real HTTP/security/service/mapper/repository/auditing against owned Mongo; no application mocks. */
@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@ActiveProfiles("test")
@Import(MongoContainerTestConfiguration.class)
@Execution(ExecutionMode.SAME_THREAD)
class ProductWriteSecurityIntegrationTest {

    private static final String PRODUCTS = "/api/v1/products";
    private static final String CATEGORY = "qa-i4c";
    private static final String SIGNING_KEY = UUID.randomUUID().toString() + UUID.randomUUID();
    private static final Set<String> RESPONSE_FIELDS = Set.of("id", "name", "description", "category", "price",
            "stock", "tags", "specs", "active", "createdAt", "updatedAt", "version");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JsonMapper json;
    @Autowired
    private JwtEncoder jwtEncoder;
    @Autowired
    private ProductRepository repository;
    @Autowired
    private MongoTemplate mongo;

    @DynamicPropertySource
    static void syntheticSigningKey(DynamicPropertyRegistry registry) {
        registry.add("app.security.jwt.secret", () -> SIGNING_KEY);
    }

    static Stream<Arguments> invalidSearchParameters() {
        return Stream.of(
                Arguments.of("category operator key", Map.of("category[$ne]", "x")),
                Arguments.of("minimum-price operator key", Map.of("minPrice[$gt]", "0")),
                Arguments.of("maximum-price operator key", Map.of("maxPrice[$lt]", "2000")),
                Arguments.of("text operator key", Map.of("q[$regex]", ".*")),
                Arguments.of("sort operator key", Map.of("sort[$where]", "name")),
                Arguments.of("page operator key", Map.of("page[$gt]", "0")),
                Arguments.of("size operator key", Map.of("size[$ne]", "0")),
                Arguments.of("malformed minimum price", Map.of("minPrice", "not-a-number")),
                Arguments.of("operator object as maximum price", Map.of("maxPrice", "{\"$ne\":null}")),
                Arguments.of("malformed page", Map.of("page", "not-a-number")),
                Arguments.of("operator object as size", Map.of("size", "{\"$gt\":0}")),
                Arguments.of("page integer overflow", Map.of("page", "2147483648")),
                Arguments.of("blank page", Map.of("page", "")),
                Arguments.of("blank size", Map.of("size", "")),
                Arguments.of("negative page", Map.of("page", "-1")),
                Arguments.of("zero size", Map.of("size", "0")),
                Arguments.of("negative size", Map.of("size", "-1")),
                Arguments.of("size integer overflow", Map.of("size", "2147483648")),
                Arguments.of("non-allowlisted sort", Map.of("sort", "passwordHash,asc")),
                Arguments.of("reversed price range", Map.of("minPrice", "20", "maxPrice", "10")),
                Arguments.of("negative price filter", Map.of("minPrice", "-1")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidSearchParameters")
    void operatorParameterNamesAndInvalidTypedFiltersAreRejected(String scenario, Map<String, String> parameters)
            throws Exception {
        requireOwnedDatabase();
        long baseline = repository.count();
        try {
            MockHttpServletRequestBuilder request = get(PRODUCTS).cookie(adminCookie());
            parameters.forEach((key, value) -> request.param(key, value));
            MvcResult result = mockMvc.perform(request).andExpect(status().isBadRequest()).andReturn();
            Map<?, ?> body = problemBody(result, 400, "Invalid request parameters",
                    "urn:problem:invalid-request-parameters", PRODUCTS);
            Object detail = body.get("detail");
            assertTrue(detail instanceof String && !((String) detail).isBlank() && ((String) detail).length() <= 200,
                    "Invalid filters must return a bounded public explanation");
            String response = result.getResponse().getContentAsString();
            for (String value : parameters.values()) {
                if (value.length() >= 4) {
                    assertFalse(response.contains(value), "Filter errors must not echo submitted operator or typed values");
                }
            }
        } finally {
            assertEquals(baseline, repository.count(), "Rejected search must not modify the owned collection");
        }
    }

    static Stream<Arguments> validPaginationParameters() {
        return Stream.of(
                Arguments.of("omitted pagination", Map.of(), 0, 20),
                Arguments.of("explicit pagination", Map.of("page", "1", "size", "2"), 1, 2),
                Arguments.of("size cap", Map.of("page", "1", "size", "2147483647"), 1, 100),
                Arguments.of("maximum allowed offset", Map.of("page", "100", "size", "100"), 100, 100));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("validPaginationParameters")
    void validPaginationRetainsDefaultsAndExistingBounds(String scenario, Map<String, String> parameters,
            int expectedPage, int expectedSize) throws Exception {
        requireOwnedDatabase();
        long baseline = repository.count();
        try {
            MockHttpServletRequestBuilder request = get(PRODUCTS).cookie(adminCookie());
            parameters.forEach((key, value) -> request.param(key, value));
            MvcResult result = mockMvc.perform(request).andExpect(status().isOk()).andReturn();
            content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON).match(result);
            Map<?, ?> body = responseBody(result);
            assertTrue(body.keySet().equals(Set.of("content", "page", "size", "totalElements", "totalPages",
                    "first", "last")), "Pagination must retain its exact response fields");
            assertEquals(expectedPage, number(body, "page"));
            assertEquals(expectedSize, number(body, "size"));
            assertEquals(baseline, number(body, "totalElements"));
        } finally {
            assertEquals(baseline, repository.count(), "Valid search must not modify the owned collection");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"id", "roles", "createdAt", "updatedAt", "unexpected", "version"})
    void unknownPostFieldsCannotCreateOwnedMongoRecords(String field) throws Exception {
        ownedFixture((name, baseline) -> {
            Map<String, Object> body = productBody(name);
            body.put(field, extraValue(field));
            MvcResult result = write(post(PRODUCTS), body).andExpect(status().isBadRequest()).andReturn();
            assertUnreadableBody(result, PRODUCTS);
            assertEquals(baseline, repository.count(), "Invalid POST must not persist any record");
            assertFalse(mongo.exists(ownership(name), Product.class), "Invalid POST must not create the qa fixture");
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"id", "roles", "createdAt", "updatedAt", "unexpected"})
    void unknownPutFieldsCannotChangeOwnedMongoSnapshots(String field) throws Exception {
        ownedFixture((name, baseline) -> {
            Map<?, ?> created = create(name);
            String id = id(created);
            Map<?, ?> initialGet = getProduct(id);
            assertRepositoryMatches(initialGet);
            Map<String, Object> body = productBody(name);
            body.put("version", number(initialGet, "version"));
            body.put("stock", 333);
            body.put("description", "QA change that must not persist");
            body.put(field, extraValue(field));
            MvcResult result = write(put(PRODUCTS + "/{id}", id), body)
                    .andExpect(status().isBadRequest()).andReturn();
            assertUnreadableBody(result, PRODUCTS + "/" + id);
            assertTrue(initialGet.equals(getProduct(id)),
                    "Rejected PUT must preserve every GET field, including id/version/auditing");
            assertRepositoryMatches(initialGet);
            assertEquals(baseline + 1, repository.count(), "Invalid PUT must preserve the owned collection count");
        });
    }

    @Test
    void validProductHasServerOwnedFieldsAndStalePutCannotOverwrite() throws Exception {
        ownedFixture((name, baseline) -> {
            Instant before = Instant.now().minusSeconds(5);
            Map<?, ?> created = create(name);
            Instant after = Instant.now().plusSeconds(5);
            String id = id(created);
            Map<?, ?> initialGet = getProduct(id);
            assertDeclaredFields(initialGet, productBody(name));
            assertTrue(number(initialGet, "version") == 0, "Mongo must generate the initial version");
            assertTrue(Objects.equals(created.get("id"), initialGet.get("id"))
                    && number(created, "version") == number(initialGet, "version"),
                    "POST and persisted GET must agree on generated identity/version");
            for (String field : List.of("createdAt", "updatedAt")) {
                Instant stored = timestamp(initialGet, field);
                assertTrue(!stored.isBefore(before) && !stored.isAfter(after), "Auditing must use server write time");
                assertTrue(timestamp(created, field).toEpochMilli() == stored.toEpochMilli(),
                        "POST/GET audit times must match at Mongo millisecond precision");
            }
            assertRepositoryMatches(initialGet);
            assertEquals(baseline + 1, repository.count());

            Map<String, Object> update = productBody(name);
            update.put("version", number(initialGet, "version"));
            update.put("stock", 7);
            update.put("price", new BigDecimal("29.95"));
            update.put("description", "Updated QA-owned fixture");
            MvcResult updatedResult = write(put(PRODUCTS + "/{id}", id), update)
                    .andExpect(status().isOk()).andReturn();
            Map<?, ?> updatedPost = responseBody(updatedResult);
            Map<?, ?> updatedGet = getProduct(id);
            assertDeclaredFields(updatedGet, update);
            assertTrue(id.equals(id(updatedGet)) && id.equals(id(updatedPost)), "Update must preserve generated id");
            assertTrue(number(updatedGet, "version") == number(initialGet, "version") + 1
                    && number(updatedPost, "version") == number(updatedGet, "version"),
                    "A current-version update must advance the server version exactly once");
            assertTrue(Objects.equals(initialGet.get("createdAt"), updatedGet.get("createdAt")),
                    "Update must preserve persisted creation time");
            assertTrue(!timestamp(updatedGet, "updatedAt").isBefore(timestamp(initialGet, "updatedAt")),
                    "Update auditing must not go backwards");
            for (String field : List.of("createdAt", "updatedAt")) {
                assertTrue(timestamp(updatedPost, field).toEpochMilli() == timestamp(updatedGet, field).toEpochMilli(),
                        "Updated response audit fields must match the persisted GET at Mongo precision");
            }
            assertRepositoryMatches(updatedGet);

            Map<String, Object> stale = new LinkedHashMap<>(update);
            stale.put("stock", 499);
            stale.put("description", "Stale QA change that must not persist");
            MvcResult conflict = write(put(PRODUCTS + "/{id}", id), stale)
                    .andExpect(status().isConflict()).andReturn();
            Map<?, ?> problem = problemBody(conflict, 409, "Concurrent update conflict",
                    "urn:problem:concurrent-update-conflict", PRODUCTS + "/" + id);
            assertTrue("The product changed while this update was being saved. Reload and retry."
                    .equals(problem.get("detail")), "Conflict detail must retain its exact public contract");
            assertTrue(updatedGet.equals(getProduct(id)),
                    "Stale PUT must preserve every latest GET field, including version and both audit times");
            assertRepositoryMatches(updatedGet);
            assertEquals(baseline + 1, repository.count(), "Stale PUT must not create or remove documents");
        });
    }

    @Test
    void productSearchReturnsLiteralCaseInsensitiveSubstringsForAdminAndUser() throws Exception {
        requireOwnedDatabase();
        long baseline = repository.count();
        List<String> ids = new java.util.ArrayList<>();
        try {
            ids.add(id(create("qa-i4c-search-lamp-alpha")));
            ids.add(id(create("qa-i4c-search-lamp-beta")));
            ids.add(id(create("qa-i4c-search-desk")));

            MvcResult userPartial = mockMvc.perform(get(PRODUCTS)
                    .param("q", "  LAMP ").param("page", "0").param("size", "1")
                    .param("sort", "name,asc").cookie(userCookie()))
                    .andExpect(status().isOk()).andReturn();
            Map<?, ?> userPage = responseBody(userPartial);
            assertEquals(2L, number(userPage, "totalElements"));
            assertEquals("qa-i4c-search-lamp-alpha", ((Map<?, ?>) ((List<?>) userPage.get("content")).get(0)).get("name"));

            MvcResult userSecondPage = mockMvc.perform(get(PRODUCTS)
                    .param("q", "lamp").param("page", "1").param("size", "1")
                    .param("sort", "name,asc").cookie(userCookie()))
                    .andExpect(status().isOk()).andReturn();
            assertEquals("qa-i4c-search-lamp-beta", ((Map<?, ?>) ((List<?>) responseBody(userSecondPage).get("content")).get(0)).get("name"));

            MvcResult adminMixedCase = mockMvc.perform(get(PRODUCTS)
                    .param("q", "DeSk").cookie(adminCookie()))
                    .andExpect(status().isOk()).andReturn();
            assertEquals(1L, number(responseBody(adminMixedCase), "totalElements"));

            MvcResult literalWildcard = mockMvc.perform(get(PRODUCTS)
                    .param("q", ".*").cookie(userCookie()))
                    .andExpect(status().isOk()).andReturn();
            assertEquals(0L, number(responseBody(literalWildcard), "totalElements"));

            MvcResult emptySearch = mockMvc.perform(get(PRODUCTS)
                    .param("q", "   ").cookie(adminCookie()))
                    .andExpect(status().isOk()).andReturn();
            assertEquals(baseline + 3, number(responseBody(emptySearch), "totalElements"));

            mockMvc.perform(get(PRODUCTS)).andExpect(status().isUnauthorized());
        } finally {
            repository.deleteAllById(ids);
            assertEquals(baseline, repository.count(), "Search fixtures must be removed");
        }
    }

    private void ownedFixture(FixtureAction action) throws Exception {
        requireOwnedDatabase();
        long baseline = repository.count();
        String name = "qa-i4c-" + UUID.randomUUID();
        try {
            action.run(name, baseline);
        } finally {
            // Exact qa-name/category ownership also cleans a write whose response/assertion failed.
            mongo.remove(ownership(name), Product.class);
            assertFalse(mongo.exists(ownership(name), Product.class), "Exact qa fixture must be removed");
            assertEquals(baseline, repository.count(), "Cleanup must restore the owned database baseline");
        }
    }

    private void requireOwnedDatabase() {
        assertEquals(MongoTestIsolationInitializer.DATABASE_NAME, mongo.getDb().getName());
    }

    private static Query ownership(String name) {
        return Query.query(Criteria.where("name").is(name).and("category").is(CATEGORY));
    }

    private Map<?, ?> create(String name) throws Exception {
        MvcResult result = write(post(PRODUCTS), productBody(name)).andExpect(status().isCreated()).andReturn();
        Map<?, ?> body = responseBody(result);
        String id = id(body);
        String location = result.getResponse().getHeader("Location");
        assertTrue(location != null && location.endsWith(PRODUCTS + "/" + id), "POST must expose its generated location");
        assertTrue(body.keySet().equals(RESPONSE_FIELDS), "Product response must contain only declared fields");
        return body;
    }

    private Map<?, ?> getProduct(String id) throws Exception {
        MvcResult result = mockMvc.perform(get(PRODUCTS + "/{id}", id).cookie(adminCookie()))
                .andExpect(status().isOk()).andReturn();
        Map<?, ?> body = responseBody(result);
        assertTrue(body.keySet().equals(RESPONSE_FIELDS), "GET snapshot must contain all and only declared fields");
        return body;
    }

    private org.springframework.test.web.servlet.ResultActions write(MockHttpServletRequestBuilder request,
            Map<String, Object> body) throws Exception {
        Csrf csrf = csrf();
        return mockMvc.perform(request.cookie(adminCookie(), csrf.cookie()).header("X-XSRF-TOKEN", csrf.token())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    private static Map<String, Object> productBody(String name) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("description", "QA-owned isolated persistence fixture");
        body.put("category", CATEGORY);
        body.put("price", new BigDecimal("12.50"));
        body.put("stock", 3);
        body.put("tags", List.of("qa", "isolated"));
        body.put("specs", Map.of("dimensions", Map.of("widthCm", 30), "features", List.of("qa", "isolated")));
        body.put("active", true);
        return body;
    }

    private static Object extraValue(String field) {
        return switch (field) {
            case "id" -> "qa-client-selected";
            case "roles" -> List.of("ADMIN");
            case "createdAt", "updatedAt" -> "2000-01-01T00:00:00Z";
            case "version" -> 42;
            default -> "qa-unknown-value";
        };
    }

    private Cookie adminCookie() {
        return roleCookie("ADMIN");
    }

    private Cookie userCookie() {
        return roleCookie("USER");
    }

    private Cookie roleCookie(String role) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("spring-react-demo")
                .subject("qa-i4c-" + UUID.randomUUID()).issuedAt(now).expiresAt(now.plusSeconds(300))
                .claim("roles", List.of(role)).build();
        return new Cookie(CookieBearerTokenResolver.COOKIE_NAME, jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue());
    }

    private Csrf csrf() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/auth/csrf")).andExpect(status().isOk()).andReturn();
        Cookie cookie = result.getResponse().getCookie("XSRF-TOKEN");
        assertNotNull(cookie, "CSRF bootstrap must issue its cookie");
        Object value = responseBody(result).get("token");
        assertTrue(value instanceof String && !((String) value).isBlank() && Objects.equals(cookie.getValue(), value),
                "CSRF bootstrap must return a matching nonblank pair");
        return new Csrf(cookie, (String) value);
    }

    private Map<?, ?> responseBody(MvcResult result) throws Exception {
        try {
            return json.readValue(result.getResponse().getContentAsString(), Map.class);
        } catch (RuntimeException ignored) {
            throw new AssertionError("Response must contain a JSON object");
        }
    }

    private Map<?, ?> problemBody(MvcResult result, int expectedStatus, String title, String type, String instance)
            throws Exception {
        content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON).match(result);
        Map<?, ?> body = responseBody(result);
        assertTrue(body.keySet().equals(Set.of("type", "title", "status", "detail", "instance")),
                "ProblemDetail must contain only declared public fields");
        assertTrue(Objects.equals(type, body.get("type")) && Objects.equals(title, body.get("title"))
                && Objects.equals(expectedStatus, body.get("status")) && Objects.equals(instance, body.get("instance")),
                "ProblemDetail type/title/status/instance must retain their exact contracts");
        String response = result.getResponse().getContentAsString();
        assertFalse(response.contains("stackTrace") || response.contains("exception") || response.contains("java.")
                || response.contains("org.springframework") || response.contains("com.vaibhav"),
                "ProblemDetail must not expose exceptions, classes or stack traces");
        return body;
    }

    private void assertUnreadableBody(MvcResult result, String instance) throws Exception {
        Map<?, ?> problem = problemBody(result, 400, "Invalid request body", "urn:problem:invalid-request-body", instance);
        assertTrue("The request body is missing or is not valid JSON.".equals(problem.get("detail")),
                "Unknown-field errors must retain their exact sanitized detail");
    }

    private static String id(Map<?, ?> body) {
        Object value = body.get("id");
        assertTrue(value instanceof String && ((String) value).matches("[a-f0-9]{24}"), "Mongo must generate an ObjectId");
        return (String) value;
    }

    private static long number(Map<?, ?> body, String field) {
        Object value = body.get(field);
        assertTrue(value instanceof Number, "Product field must be numeric");
        return ((Number) value).longValue();
    }

    private static BigDecimal price(Map<?, ?> body) {
        try {
            return new BigDecimal(Objects.toString(body.get("price"), ""));
        } catch (NumberFormatException ignored) {
            throw new AssertionError("Product price must be a decimal number");
        }
    }

    private static Instant timestamp(Map<?, ?> body, String field) {
        Object value = body.get(field);
        assertTrue(value instanceof String, "Product auditing must supply an ISO instant");
        try {
            return Instant.parse((String) value);
        } catch (DateTimeParseException ignored) {
            throw new AssertionError("Product audit timestamp must be a valid instant");
        }
    }

    private static void assertDeclaredFields(Map<?, ?> actual, Map<String, Object> expected) {
        for (String field : List.of("name", "description", "category", "tags", "specs", "active")) {
            assertTrue(Objects.equals(actual.get(field), expected.get(field)), "Persisted declared field must match input");
        }
        assertTrue(price(actual).compareTo((BigDecimal) expected.get("price")) == 0
                && number(actual, "stock") == ((Number) expected.get("stock")).longValue(),
                "Persisted price and stock must match declared input");
    }

    private void assertRepositoryMatches(Map<?, ?> snapshot) {
        Product stored = repository.findById(id(snapshot)).orElseThrow();
        assertTrue(Objects.equals(stored.getId(), snapshot.get("id"))
                && Objects.equals(stored.getName(), snapshot.get("name"))
                && Objects.equals(stored.getDescription(), snapshot.get("description"))
                && Objects.equals(stored.getCategory(), snapshot.get("category"))
                && Objects.equals(stored.getTags(), snapshot.get("tags"))
                && Objects.equals(stored.getSpecs(), snapshot.get("specs"))
                && Objects.equals(stored.isActive(), snapshot.get("active")), "Repository must match GET declared fields");
        assertTrue(stored.getPrice().compareTo(price(snapshot)) == 0 && stored.getStock() == number(snapshot, "stock")
                && Objects.equals(stored.getVersion(), number(snapshot, "version")), "Repository numeric/version fields must match GET");
        assertNotNull(stored.getCreatedAt(), "Repository must retain creation auditing");
        assertNotNull(stored.getUpdatedAt(), "Repository must retain modification auditing");
        assertTrue(stored.getCreatedAt().toEpochMilli() == timestamp(snapshot, "createdAt").toEpochMilli()
                && stored.getUpdatedAt().toEpochMilli() == timestamp(snapshot, "updatedAt").toEpochMilli(),
                "Repository must match both GET audit timestamps at persisted precision");
    }

    @FunctionalInterface
    private interface FixtureAction {
        void run(String name, long baseline) throws Exception;
    }

    private record Csrf(Cookie cookie, String token) {
        @Override
        public String toString() {
            return "Csrf[redacted]";
        }
    }
}
