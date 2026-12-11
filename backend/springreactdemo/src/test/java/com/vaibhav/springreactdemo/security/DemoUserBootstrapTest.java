package com.vaibhav.springreactdemo.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.vaibhav.springreactdemo.user.User;
import com.vaibhav.springreactdemo.user.UserRepository;

class DemoUserBootstrapTest {

    private static final String ADMIN_PASSWORD = "sample-admin-bootstrap";
    private static final String DEMO_PASSWORD = "sample-read-only-bootstrap";
    private final UserRepository users = mock(UserRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final MockEnvironment environment = new MockEnvironment();

    @Test
    void insertsSeparateAccountsAndPreservesTheirHashesOnRestart() {
        when(encoder.encode(ADMIN_PASSWORD)).thenReturn("admin-hash");
        when(encoder.encode(DEMO_PASSWORD)).thenReturn("demo-hash");
        var bootstrap = bootstrap(ADMIN_PASSWORD, DEMO_PASSWORD);
        bootstrap.run();
        var accounts = ArgumentCaptor.forClass(User.class);
        verify(users, times(2)).insert(accounts.capture());
        var admin = accounts.getAllValues().getFirst();
        var demo = accounts.getAllValues().getLast();
        assertEquals("admin", admin.getUsername());
        assertEquals(Set.of("ADMIN"), admin.getRoles());
        assertEquals("admin-hash", admin.getPasswordHash());
        assertEquals("demo", demo.getUsername());
        assertEquals(Set.of("USER"), demo.getRoles());
        assertEquals("demo-hash", demo.getPasswordHash());

        when(users.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(users.findByUsername("demo")).thenReturn(Optional.of(demo));
        clearInvocations(users, encoder);
        bootstrap("rotated-admin-input", "rotated-demo-input").run();
        verify(users).findByUsername("admin");
        verify(users).findByUsername("demo");
        verifyNoMoreInteractions(users);
        verifyNoInteractions(encoder);
    }

    @Test
    void refusesANameCollisionWithUnexpectedRolesBeforeWritingEitherAccount() {
        when(users.findByUsername("demo")).thenReturn(Optional.of(new User("demo", "existing", Set.of("ADMIN"))));
        assertThrows(IllegalStateException.class, () -> bootstrap(ADMIN_PASSWORD, DEMO_PASSWORD).run());
        verify(users, never()).insert(any(User.class));
        verifyNoInteractions(encoder);
    }

    @Test
    void refusesUnsafePasswordsBeforeDatabaseAccess() {
        assertThrows(IllegalStateException.class, () -> bootstrap("short", DEMO_PASSWORD).run());
        assertThrows(IllegalStateException.class, () -> bootstrap(ADMIN_PASSWORD, ADMIN_PASSWORD).run());
        assertThrows(IllegalStateException.class, () -> bootstrap(ADMIN_PASSWORD, "x".repeat(73)).run());
        verifyNoInteractions(users, encoder);
    }

    @Test
    void refusesCombinedDevAndTestProfiles() {
        environment.setActiveProfiles("demo", "dev");
        assertThrows(IllegalStateException.class, () -> bootstrap(ADMIN_PASSWORD, DEMO_PASSWORD));
        environment.setActiveProfiles("demo", "test");
        assertThrows(IllegalStateException.class, () -> bootstrap(ADMIN_PASSWORD, DEMO_PASSWORD));
        verifyNoInteractions(users, encoder);
    }

    private DemoUserBootstrap bootstrap(String adminPassword, String demoPassword) {
        return new DemoUserBootstrap(users, encoder, environment, adminPassword, demoPassword);
    }
}
