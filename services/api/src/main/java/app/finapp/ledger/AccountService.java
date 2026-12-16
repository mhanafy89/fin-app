package app.finapp.ledger;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import app.finapp.common.ApiException;
import app.finapp.common.IdempotencyService;
import app.finapp.identity.CurrentUser;
import app.finapp.ledger.JournalWriter.Line;
import app.finapp.ledger.JournalWriter.SystemAccount;
import app.finapp.ledger.JournalWriter.TxnType;
import app.finapp.money.Money;

/**
 * Manual accounts (PRD FR-002). Balance is always derived from posted journal lines; the opening
 * balance is itself a posted entry against opening-balance equity, never income (ADR 0002).
 */
@Service
public class AccountService {

    /** Account types accepted in slice 1; liability types arrive with ADR 0004 (Phase 2). */
    public enum AccountType { CASH, BANK, WALLET, OTHER }

    /**
     * {@code lastReconciledAt} is the latest reconciliation, or account creation when the opening
     * balance is still the last balance the user stated (ADR 0008).
     */
    public record Account(UUID id, String name, AccountType type, String kind, String currency,
                          Money balance, OffsetDateTime createdAt, OffsetDateTime lastReconciledAt,
                          boolean stale) {
    }

    public record NewAccount(String name, AccountType type, String currency,
                             @Nullable Money openingBalance, @Nullable LocalDate openingDate) {
    }

    private final JdbcClient jdbc;
    private final IdempotencyService idempotency;
    private final JournalWriter journal;
    private final Clock clock;
    private final Duration staleAfter;

    public AccountService(JdbcClient jdbc, IdempotencyService idempotency, JournalWriter journal, Clock clock,
                          @Value("${finapp.reconciliation.stale-after:P30D}") Duration staleAfter) {
        this.jdbc = jdbc;
        this.idempotency = idempotency;
        this.journal = journal;
        this.clock = clock;
        this.staleAfter = staleAfter;
    }

    @Transactional
    public IdempotencyService.Outcome create(CurrentUser user, String idempotencyKey, NewAccount request) {
        String name = request.name().strip();
        Money opening = request.openingBalance();
        if (opening != null && !opening.currency().equals(request.currency())) {
            throw ApiException.unprocessable("CURRENCY_MISMATCH",
                    "Opening balance currency must match the account currency");
        }
        LocalDate today = user.today(clock);
        LocalDate openingDate = request.openingDate() == null ? today : request.openingDate();
        if (openingDate.isAfter(today)) {
            throw ApiException.unprocessable("FUTURE_DATE", "Opening date cannot be in the future");
        }
        String fingerprint = String.join("|", name, request.type().name(), request.currency(),
                opening == null ? "" : Long.toString(opening.minor()), openingDate.toString());

        return idempotency.execute(user.id(), "account.create", idempotencyKey, fingerprint, id -> {
            jdbc.sql("""
                            insert into account (id, user_id, name, type, kind, currency)
                            values (:id, :userId, :name, :type, 'ASSET', :currency)
                            """)
                    .param("id", id).param("userId", user.id()).param("name", name)
                    .param("type", request.type().name()).param("currency", request.currency())
                    .update();
            if (opening != null && opening.minor() != 0) {
                journal.post(new JournalWriter.Entry(UUID.randomUUID(), user.id(), TxnType.OPENING_BALANCE,
                        openingDate, null, null, List.of(
                        Line.account(id, opening),
                        Line.system(SystemAccount.OPENING_BALANCE_EQUITY, opening.negate()))));
            }
        });
    }

    @Transactional(readOnly = true)
    public List<Account> list(CurrentUser user) {
        return jdbc.sql(SELECT + " where a.user_id = :userId and a.archived_at is null order by a.created_at, a.id")
                .param("userId", user.id())
                .query((rs, n) -> map(rs, staleBefore()))
                .list();
    }

    @Transactional(readOnly = true)
    public Account get(CurrentUser user, UUID id) {
        return find(user, id).orElseThrow(() -> ApiException.notFound("Account"));
    }

    java.util.Optional<Account> find(CurrentUser user, UUID id) {
        return jdbc.sql(SELECT + " where a.id = :id and a.user_id = :userId and a.archived_at is null")
                .param("id", id).param("userId", user.id())
                .query((rs, n) -> map(rs, staleBefore()))
                .optional();
    }

    private Instant staleBefore() {
        return clock.instant().minus(staleAfter);
    }

    private static final String SELECT = """
            select a.id, a.name, a.type, a.kind, a.currency, a.created_at,
                   coalesce((select sum(l.amount_minor) from journal_line l where l.account_id = a.id), 0) as balance_minor,
                   coalesce((select max(r.reconciled_at) from reconciliation r where r.account_id = a.id),
                            a.created_at) as last_reconciled_at
            from account a
            """;

    private static Account map(java.sql.ResultSet rs, Instant staleBefore) throws java.sql.SQLException {
        String currency = rs.getString("currency");
        OffsetDateTime lastReconciledAt = rs.getObject("last_reconciled_at", OffsetDateTime.class);
        return new Account(
                rs.getObject("id", UUID.class),
                rs.getString("name"),
                AccountType.valueOf(rs.getString("type")),
                rs.getString("kind"),
                currency,
                new Money(currency, rs.getLong("balance_minor")),
                rs.getObject("created_at", OffsetDateTime.class),
                lastReconciledAt,
                lastReconciledAt.toInstant().isBefore(staleBefore));
    }
}
