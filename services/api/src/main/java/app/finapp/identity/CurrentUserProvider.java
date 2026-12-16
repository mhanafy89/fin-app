package app.finapp.identity;

import java.time.ZoneId;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * Resolves the authenticated JWT subject to an application user, creating the user on first
 * sight. The identity provider owns credentials; this table only maps subjects to owners.
 */
@Component
public class CurrentUserProvider {

    private final JdbcClient jdbc;
    private final ZoneId defaultZone;

    public CurrentUserProvider(JdbcClient jdbc, @Value("${finapp.default-time-zone}") String defaultZone) {
        this.jdbc = jdbc;
        this.defaultZone = ZoneId.of(defaultZone);
    }

    public CurrentUser get() {
        if (!(SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken token)) {
            throw new IllegalStateException("No authenticated JWT in security context");
        }
        String subject = token.getToken().getSubject();
        if (subject == null || subject.isBlank()) {
            throw new IllegalStateException("JWT has no subject");
        }
        jdbc.sql("""
                        insert into app_user (id, subject, time_zone) values (:id, :subject, :zone)
                        on conflict (subject) do nothing
                        """)
                .param("id", UUID.randomUUID()).param("subject", subject).param("zone", defaultZone.getId())
                .update();
        return jdbc.sql("select id, time_zone from app_user where subject = :subject")
                .param("subject", subject)
                .query((rs, n) -> new CurrentUser(rs.getObject("id", UUID.class), ZoneId.of(rs.getString("time_zone"))))
                .single();
    }
}
