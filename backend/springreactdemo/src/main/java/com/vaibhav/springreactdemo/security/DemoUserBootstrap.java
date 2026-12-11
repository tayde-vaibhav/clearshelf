package com.vaibhav.springreactdemo.security;

import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.vaibhav.springreactdemo.user.User;
import com.vaibhav.springreactdemo.user.UserRepository;

@Component
@Profile("demo")
@Order(0)
final class DemoUserBootstrap implements CommandLineRunner {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final String adminPassword;
    private final String demoPassword;

    DemoUserBootstrap(UserRepository users, PasswordEncoder encoder, Environment environment,
            @Value("${DEMO_ADMIN_PASSWORD:}") String adminPassword,
            @Value("${DEMO_USER_PASSWORD:}") String demoPassword) {
        if (environment.acceptsProfiles(Profiles.of("dev", "test"))) {
            throw new IllegalStateException("The demo profile cannot run with dev or test");
        }
        this.users = users;
        this.encoder = encoder;
        this.adminPassword = adminPassword;
        this.demoPassword = demoPassword;
    }

    @Override
    public void run(String... args) {
        DemoConfigurationValidation.validatePasswords(adminPassword, demoPassword);

        boolean adminMissing = isMissing("admin", "ADMIN");
        boolean demoMissing = isMissing("demo", "USER");
        if (adminMissing) {
            users.insert(new User("admin", encoder.encode(adminPassword), Set.of("ADMIN")));
        }
        if (demoMissing) {
            users.insert(new User("demo", encoder.encode(demoPassword), Set.of("USER")));
        }
    }

    private boolean isMissing(String username, String role) {
        var existing = users.findByUsername(username);
        if (existing.isPresent() && !existing.get().getRoles().equals(Set.of(role))) {
            throw new IllegalStateException("Existing account has incompatible roles for " + username);
        }
        return existing.isEmpty();
    }

}
