package app.finapp.identity;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import app.finapp.common.ApiException;

/**
 * Local-development identity only. Signs short-lived tokens with an RSA key generated at startup,
 * so no signing secret exists in source control and tokens die with the process. Never active
 * outside the {@code dev} profile; production uses an external OIDC provider (ADR 0006).
 */
@Configuration
@Profile("dev")
public class DevAuthConfig {

    private final KeyPair keyPair = generate();

    @Bean
    JwtDecoder jwtDecoder() {
        return NimbusJwtDecoder.withPublicKey((RSAPublicKey) keyPair.getPublic()).build();
    }

    @Bean
    JwtEncoder devJwtEncoder() {
        return NimbusJwtEncoder.withKeyPair((RSAPublicKey) keyPair.getPublic(), (RSAPrivateKey) keyPair.getPrivate())
                .build();
    }

    /** Lets the Expo web build on localhost:8081 call the dev API. Dev profile only. */
    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        var config = new CorsConfiguration();
        config.setAllowedOrigins(List.of("http://localhost:8081"));
        config.setAllowedMethods(List.of("GET", "POST", "PUT"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key"));
        config.setExposedHeaders(List.of("Idempotent-Replayed"));
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    private static KeyPair generate() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public record DevTokenRequest(String subject) {
    }

    @RestController
    @Profile("dev")
    public static class DevTokenController {

        private final JwtEncoder encoder;
        private final Clock clock;

        public DevTokenController(JwtEncoder encoder, Clock clock) {
            this.encoder = encoder;
            this.clock = clock;
        }

        @PostMapping("/dev/token")
        Map<String, Object> token(@RequestBody DevTokenRequest request) {
            String subject = request.subject();
            if (subject == null || !subject.matches("[a-z0-9-]{3,40}")) {
                throw ApiException.badRequest("INVALID_SUBJECT", "subject must match [a-z0-9-]{3,40}");
            }
            var now = clock.instant();
            var claims = JwtClaimsSet.builder()
                    .issuer("finapp-dev")
                    .subject("dev|" + subject)
                    .issuedAt(now)
                    .expiresAt(now.plus(Duration.ofHours(12)))
                    .build();
            var header = JwsHeader.with(SignatureAlgorithm.RS256).build();
            String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
            return Map.of("accessToken", token, "tokenType", "Bearer");
        }
    }
}
