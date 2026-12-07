package com.vaibhav.springreactdemo.api;

import org.springframework.boot.actuate.endpoint.OperationResponseBody;
import org.springframework.boot.health.actuate.endpoint.HealthDescriptor;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/** Limits only the public root health representation; does not alter health evaluation or security. */
@RestControllerAdvice
public class PublicHealthResponseAdvice implements ResponseBodyAdvice<Object> {

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        // Actuator's handler declares Object, so scope by the actual body and request below.
        return true;
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType selectedContentType,
            Class<? extends HttpMessageConverter<?>> selectedConverterType,
            ServerHttpRequest request, ServerHttpResponse response) {
        String contextPath = request instanceof ServletServerHttpRequest servletRequest
                ? servletRequest.getServletRequest().getContextPath() : "";
        if (HttpMethod.GET.equals(request.getMethod())
                && (contextPath + "/actuator/health").equals(request.getURI().getPath())
                && body instanceof HealthDescriptor health) {
            // Never modify HTTP status/headers, disable probes or serialize groups/components/details.
            return new HealthStatusResponse(health.getStatus().getCode());
        }
        return body;
    }

    // Preserve compatibility with Actuator's dedicated OperationResponseBody converter.
    public record HealthStatusResponse(String status) implements OperationResponseBody {
    }
}
