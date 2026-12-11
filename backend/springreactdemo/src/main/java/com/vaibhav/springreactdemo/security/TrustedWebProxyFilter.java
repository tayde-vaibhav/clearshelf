package com.vaibhav.springreactdemo.security;

import java.io.IOException;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Collections;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.env.Environment;
import org.springframework.web.filter.OncePerRequestFilter;

final class TrustedWebProxyFilter extends OncePerRequestFilter {
    private final String token;
    private final String publicHost;

    TrustedWebProxyFilter(Environment environment) {
        token = environment.getProperty("app.web-proxy-token", "");
        publicHost = environment.getProperty("APP_HOST", "");
        if (!token.matches("[a-f0-9]{64}")) {
            throw new IllegalStateException("Path mode requires a 256-bit web proxy credential");
        }
        DemoConfigurationValidation.requireHttpsOrigin("https://" + publicHost);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if ("/actuator/health".equals(request.getRequestURI())
                && InetAddress.ofLiteral(request.getRemoteAddr()).isLoopbackAddress()) {
            chain.doFilter(request, response);
            return;
        }
        String supplied = singleHeader(request, "X-ClearShelf-Web");
        String client = singleHeader(request, "X-ClearShelf-Client");
        String protocol = singleHeader(request, "X-ClearShelf-Protocol");
        if (supplied == null || !MessageDigest.isEqual(token.getBytes(StandardCharsets.US_ASCII),
                supplied.getBytes(StandardCharsets.UTF_8)) || !"https".equals(protocol)
                || request.getHeader("Forwarded") != null || request.getHeader("X-Forwarded-For") != null
                || request.getHeader("X-Forwarded-Proto") != null || client == null || client.contains("%")) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        String address;
        try {
            address = InetAddress.ofLiteral(client).getHostAddress();
        } catch (IllegalArgumentException ignored) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        chain.doFilter(new HttpServletRequestWrapper(request) {
            @Override public String getRemoteAddr() { return address; }
            @Override public String getScheme() { return "https"; }
            @Override public boolean isSecure() { return true; }
            @Override public String getServerName() { return publicHost; }
            @Override public int getServerPort() { return 443; }
            @Override public StringBuffer getRequestURL() {
                return new StringBuffer("https://" + publicHost + getRequestURI());
            }
        }, response);
    }

    private static String singleHeader(HttpServletRequest request, String name) {
        var values = Collections.list(request.getHeaders(name));
        return values.size() == 1 ? values.getFirst() : null;
    }
}
