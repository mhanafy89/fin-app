package app.finapp.common;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Makes create operations safe to retry (PRD §11, Appendix A "Offline duplicate retry").
 *
 * <p>The key is claimed in the caller's database transaction before any work happens. A concurrent
 * request with the same key blocks on the primary key until the first one commits or rolls back.
 */
@Service
public class IdempotencyService {

    private final JdbcClient jdbc;

    public IdempotencyService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record Outcome(UUID resourceId, boolean replayed) {
    }

    /**
     * Runs {@code create} with a fresh resource id unless {@code key} was already used for this
     * user and scope. Must be called inside the caller's transaction.
     *
     * @param fingerprint canonical description of the request; a reused key with a different
     *                    fingerprint is rejected with 422 IDEMPOTENCY_KEY_REUSED
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Outcome execute(UUID userId, String scope, String key, String fingerprint, Consumer<UUID> create) {
        if (key == null || key.length() < 8 || key.length() > 128) {
            throw ApiException.badRequest("INVALID_IDEMPOTENCY_KEY",
                    "Idempotency-Key must be 8 to 128 characters");
        }
        String hash = sha256(scope + "\n" + fingerprint);
        UUID resourceId = UUID.randomUUID();
        int inserted = jdbc.sql("""
                        insert into idempotency_record (user_id, scope, key, request_hash, resource_id)
                        values (:userId, :scope, :key, :hash, :resourceId)
                        on conflict do nothing
                        """)
                .param("userId", userId).param("scope", scope).param("key", key)
                .param("hash", hash).param("resourceId", resourceId)
                .update();
        if (inserted == 1) {
            create.accept(resourceId);
            return new Outcome(resourceId, false);
        }
        Existing existing = find(userId, scope, key).orElseThrow(
                () -> new IllegalStateException("Idempotency record vanished"));
        if (!existing.requestHash().equals(hash)) {
            throw ApiException.unprocessable("IDEMPOTENCY_KEY_REUSED",
                    "This Idempotency-Key was already used for a different request");
        }
        return new Outcome(existing.resourceId(), true);
    }

    private record Existing(String requestHash, UUID resourceId) {
    }

    private Optional<Existing> find(UUID userId, String scope, String key) {
        return jdbc.sql("""
                        select request_hash, resource_id from idempotency_record
                        where user_id = :userId and scope = :scope and key = :key
                        """)
                .param("userId", userId).param("scope", scope).param("key", key)
                .query((rs, n) -> new Existing(rs.getString(1), rs.getObject(2, UUID.class)))
                .optional();
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
