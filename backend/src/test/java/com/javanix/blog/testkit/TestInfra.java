package com.javanix.blog.testkit;

import com.javanix.blog.identity.internal.persistence.UserRepository;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.session.SessionRepository;

@TestConfiguration(proxyBeanMethods = false)
public class TestInfra {

    @Bean
    TestUsers testUsers(SessionRepository<?> sessions, UserRepository users, ApplicationEventPublisher events) {
        return new TestUsers(sessions, users, events);
    }
}
