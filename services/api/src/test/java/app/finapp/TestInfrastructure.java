package app.finapp;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Real PostgreSQL via Testcontainers, a fixed clock, and a JWT decoder that rejects every token
 * (tests authenticate with spring-security-test's {@code jwt()} instead).
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestInfrastructure {

    /** "Now" for every test: 16 Dec 2026, 10:00 UTC (12:00 in Cairo). */
    public static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer(DockerImageName.parse("postgres:17"));
    }

    @Bean
    @Primary
    Clock fixedClock() {
        return Clock.fixed(NOW, ZoneOffset.UTC);
    }

    @Bean
    JwtDecoder rejectingJwtDecoder() {
        return token -> {
            throw new JwtException("Real tokens are not accepted in tests");
        };
    }
}
