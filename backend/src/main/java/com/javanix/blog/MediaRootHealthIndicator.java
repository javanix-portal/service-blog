package com.javanix.blog;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;

/** Checks that the configured media volume is present and writable before reporting readiness. */
@Component("mediaRoot")
class MediaRootHealthIndicator implements HealthIndicator {

    private final Path root;

    MediaRootHealthIndicator(BlogProperties properties) {
        this.root = properties.media().root().toAbsolutePath().normalize();
    }

    @Override
    public Health health() {
        Path probe = root.resolve(".readiness-" + UUID.randomUUID());
        try {
            if (!Files.isDirectory(root) || !Files.isReadable(root) || !Files.isWritable(root)) {
                return Health.down().withDetail("mediaRoot", "not readable and writable directory").build();
            }
            Files.createFile(probe);
            Files.delete(probe);
            return Health.up().build();
        } catch (IOException | SecurityException e) {
            try {
                Files.deleteIfExists(probe);
            } catch (IOException | SecurityException ignored) {
                // Preserve the original access failure in the health result.
            }
            return Health.down().withDetail("mediaRoot", e.getClass().getSimpleName()).build();
        }
    }
}

@Configuration(proxyBeanMethods = false)
class MediaRootInitialization {

    @Bean
    ApplicationRunner initializeMediaRoot(BlogProperties properties) {
        return args -> Files.createDirectories(properties.media().root().toAbsolutePath().normalize());
    }
}
