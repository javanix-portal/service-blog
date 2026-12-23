package com.javanix.blog.testkit;

import com.javanix.portal.testkit.PortalIntegrationTest;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.context.annotation.Import;

/**
 * Full-stack test on real Postgres, an OIDC stub and MockMvc (the shared {@link PortalIntegrationTest}) plus this app's
 * fixtures. Every class using it shares one cached Spring context, so do not add per-class configuration to it.
 * Inject {@link com.javanix.portal.testkit.Api} and {@link TestUsers}; test data is never cleaned up, ids are random.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@PortalIntegrationTest
@Import(TestInfra.class)
public @interface IntegrationTest {
}
