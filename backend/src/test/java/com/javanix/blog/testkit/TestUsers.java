package com.javanix.blog.testkit;

import com.javanix.blog.identity.internal.persistence.UserEntity;
import com.javanix.blog.identity.internal.persistence.UserRepository;
import com.javanix.portal.identity.UserCreatedEvent;
import com.javanix.portal.identity.UserPrincipal;
import com.javanix.portal.testkit.Api;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.test.util.ReflectionTestUtils;

/** Test-only user factory: the local user row plus a real JDBC session, so requests pass the production filter chain. */
public class TestUsers {

    private final SessionRepository<?> sessions;
    private final UserRepository users;
    private final ApplicationEventPublisher events;

    TestUsers(SessionRepository<?> sessions, UserRepository users, ApplicationEventPublisher events) {
        this.sessions = sessions;
        this.users = users;
        this.events = events;
    }

    /** A user without the sign-up samples. */
    public TestUser create() {
        var id = UUID.randomUUID();
        users.save(new UserEntity(id, Instant.now()));
        return sessionFor(id);
    }

    /** A real sign-up: the event gives the user its two sample drafts. */
    public TestUser signUp() {
        var user = create();
        events.publishEvent(new UserCreatedEvent(user.id(), "en"));
        return user;
    }

    public TwoUsers two() {
        return new TwoUsers(create(), create());
    }

    public TestUser sessionFor(UUID userId) {
        var context = new SecurityContextImpl(UsernamePasswordAuthenticationToken.authenticated(
                new UserPrincipal(userId, null, "Name " + userId, null), null, List.of(new SimpleGrantedAuthority("ROLE_USER"))));
        return new TestUser(userId, save(sessions, context));
    }

    // UserEntity has no mutator (production never needs one), hence the reflection.
    public void setDisabled(UUID userId, boolean disabled) {
        var user = users.findById(userId).orElseThrow();
        ReflectionTestUtils.setField(user, "disabledAt", disabled ? Instant.now() : null);
        users.save(user);
    }

    public record TwoUsers(TestUser a, TestUser b) { }

    public record TestUser(UUID id, String sessionId) implements Api.SessionCarrier {
        /** DefaultCookieSerializer base64-encodes the session id. */
        @Override
        public Cookie cookie() {
            return new Cookie("SESSION", Base64.getEncoder().encodeToString(sessionId.getBytes(StandardCharsets.UTF_8)));
        }
    }

    private static <S extends Session> String save(SessionRepository<S> repository, SecurityContextImpl context) {
        S session = repository.createSession();
        session.setAttribute("SPRING_SECURITY_CONTEXT", context);
        repository.save(session);
        return session.getId();
    }
}
