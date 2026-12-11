package com.vaibhav.springreactdemo.security;

import org.springframework.core.env.Environment;

final class PublicCookieScope {
    private PublicCookieScope() {}

    static String path(Environment environment) {
        String path = environment.getProperty("app.public-cookie-path", "/");
        if (!"/".equals(path) && !"/clearshelf/".equals(path)) {
            throw new IllegalStateException("Invalid public cookie path");
        }
        return path;
    }

    static String access(Environment environment) {
        return "/".equals(path(environment)) ? CookieBearerTokenResolver.COOKIE_NAME : "CLEARSHELF_ACCESS";
    }

    static String csrf(Environment environment) {
        return "/".equals(path(environment)) ? "XSRF-TOKEN" : "CLEARSHELF_XSRF";
    }
}
