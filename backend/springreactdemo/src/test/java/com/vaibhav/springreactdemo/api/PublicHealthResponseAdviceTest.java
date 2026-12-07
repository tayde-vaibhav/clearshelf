package com.vaibhav.springreactdemo.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.actuate.endpoint.OperationResponseBody;
import org.springframework.boot.health.actuate.endpoint.HealthDescriptor;
import org.springframework.boot.health.actuate.endpoint.SystemHealthDescriptor;
import org.springframework.boot.health.contributor.Status;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import tools.jackson.databind.json.JsonMapper;

/** Docker-free boundary checks; the real Boot health integration assertion remains unchanged. */
class PublicHealthResponseAdviceTest {

    private final PublicHealthResponseAdvice advice = new PublicHealthResponseAdvice();

    static Stream<Arguments> healthStatuses() {
        return Stream.of(Arguments.of(Status.UP, HttpStatus.OK),
                Arguments.of(Status.DOWN, HttpStatus.SERVICE_UNAVAILABLE),
                Arguments.of(Status.OUT_OF_SERVICE, HttpStatus.SERVICE_UNAVAILABLE),
                Arguments.of(Status.UNKNOWN, HttpStatus.OK));
    }

    @ParameterizedTest
    @MethodSource("healthStatuses")
    void rootHealthContainsOnlyStatusAndPreservesHttpStatusAndHeaders(Status status, HttpStatus httpStatus)
            throws Exception {
        // The sealed base cannot be mocked; inline Mockito can mock this final root subtype.
        HealthDescriptor health = mock(SystemHealthDescriptor.class);
        when(health.getStatus()).thenReturn(status);
        var request = new ServletServerHttpRequest(new MockHttpServletRequest("GET", "/actuator/health"));
        var servletResponse = new MockHttpServletResponse();
        var response = new ServletServerHttpResponse(servletResponse);
        response.setStatusCode(httpStatus);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        response.getHeaders().setCacheControl("no-store");
        response.getHeaders().set("X-QA-Health", "preserved");
        var headers = new HttpHeaders();
        response.getHeaders().forEach((name, values) -> headers.put(name, List.copyOf(values)));

        Object result = advice.beforeBodyWrite(health, returnType(), MediaType.APPLICATION_JSON,
                JacksonJsonHttpMessageConverter.class, request, response);

        var dto = assertInstanceOf(PublicHealthResponseAdvice.HealthStatusResponse.class, result);
        assertInstanceOf(OperationResponseBody.class, dto);
        assertEquals(status.getCode(), dto.status());
        JsonMapper json = JsonMapper.builder().build();
        assertEquals(Map.of("status", status.getCode()),
                json.readValue(json.writeValueAsString(dto), Map.class));
        assertEquals(httpStatus.value(), servletResponse.getStatus(), "Advice must not mask a failing health status");
        assertEquals(headers, response.getHeaders(), "Advice must leave response headers unchanged");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/products", "/actuator/health/liveness", "/actuator/health/readiness",
            "/actuator/health/", "/actuator/env", "/actuator/healthcheck"})
    void otherPathsRetainTheirOriginalBody(String path) throws Exception {
        HealthDescriptor body = mock(SystemHealthDescriptor.class);
        Object result = write(body, new MockHttpServletRequest("GET", path));
        assertSame(body, result, "Only the exact root health path may be reshaped");
        verifyNoInteractions(body);
    }

    @ParameterizedTest
    @ValueSource(strings = {"HEAD", "POST", "PUT", "DELETE", "OPTIONS"})
    void otherMethodsRetainTheirOriginalBody(String method) throws Exception {
        HealthDescriptor body = mock(SystemHealthDescriptor.class);
        assertSame(body, write(body, new MockHttpServletRequest(method, "/actuator/health")));
        verifyNoInteractions(body);
    }

    static Stream<Arguments> nonHealthBodies() {
        return Stream.of(Arguments.of((Object) null), Arguments.of("qa-non-health"),
                Arguments.of(Map.of("status", "UP", "groups", List.of("qa-fixture"))),
                Arguments.of(ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "QA failure")));
    }

    @ParameterizedTest
    @MethodSource("nonHealthBodies")
    void nonHealthAndProblemDetailBodiesRemainUnchanged(Object body) throws Exception {
        assertSame(body, write(body, new MockHttpServletRequest("GET", "/actuator/health")),
                "Non-health responses, including ProblemDetail, must retain their original contract");
    }

    @Test
    void contextPathAndQueryDoNotExposeRootHealthMetadata() throws Exception {
        var request = new MockHttpServletRequest("GET", "/qa/actuator/health");
        request.setContextPath("/qa");
        request.setQueryString("qa=true");
        HealthDescriptor health = mock(SystemHealthDescriptor.class);
        when(health.getStatus()).thenReturn(Status.UP);
        var dto = assertInstanceOf(PublicHealthResponseAdvice.HealthStatusResponse.class, write(health, request));
        assertEquals("UP", dto.status());
    }

    @Test
    void supportsActuatorObjectReturnTypeWithScopeCheckedBeforeWriting() throws Exception {
        assertTrue(advice.supports(returnType(), JacksonJsonHttpMessageConverter.class));
    }

    private Object write(Object body, MockHttpServletRequest request) throws Exception {
        return advice.beforeBodyWrite(body, returnType(), MediaType.APPLICATION_JSON,
                JacksonJsonHttpMessageConverter.class, new ServletServerHttpRequest(request),
                new ServletServerHttpResponse(new MockHttpServletResponse()));
    }

    private static MethodParameter returnType() throws Exception {
        return new MethodParameter(ReturnTypeFixture.class.getDeclaredMethod("health"), -1);
    }

    private abstract static class ReturnTypeFixture {
        abstract Object health();
    }
}
