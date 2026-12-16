package app.finapp.identity;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

/** The authenticated user that owns every resource touched by a request. */
public record CurrentUser(UUID id, ZoneId timeZone) {

    public LocalDate today(Clock clock) {
        return LocalDate.now(clock.withZone(timeZone));
    }
}
