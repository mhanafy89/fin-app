package app.finapp.ledger;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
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
 * Reconciles a manual account against the balance the user actually sees (ADR 0008). The ledger
 * is never overwritten: a difference is posted as a labeled balance adjustment, which is neither
 * income nor spending and changes available to assign in the account's currency.
 */
@Service
public class ReconciliationService {

    public record Reconciliation(UUID id, UUID accountId, OffsetDateTime reconciledAt, LocalDate effectiveDate,
                                 Money ledgerBalance, Money actualBalance, Money adjustment,
                                 @Nullable UUID adjustmentTransactionId) {
    }

    private final JdbcClient jdbc;
    private final IdempotencyService idempotency;
    private final JournalWriter journal;
    private final AccountService accounts;
    private final Clock clock;

    public ReconciliationService(JdbcClient jdbc, IdempotencyService idempotency, JournalWriter journal,
                                 AccountService accounts, Clock clock) {
        this.jdbc = jdbc;
        this.idempotency = idempotency;
        this.journal = journal;
        this.accounts = accounts;
        this.clock = clock;
    }

    @Transactional
    public IdempotencyService.Outcome reconcile(CurrentUser user, String idempotencyKey, UUID accountId,
                                                Money actualBalance) {
        var account = accounts.find(user, accountId).orElseThrow(() -> ApiException.notFound("Account"));
        if (!actualBalance.currency().equals(account.currency())) {
            throw ApiException.unprocessable("CURRENCY_MISMATCH",
                    "Actual balance currency must match the account currency");
        }
        String fingerprint = accountId + "|" + actualBalance.currency() + "|" + actualBalance.minor();

        return idempotency.execute(user.id(), "account.reconcile", idempotencyKey, fingerprint, id -> {
            // Locking the account blocks concurrent journal inserts (their foreign-key check needs a
            // key-share lock), so the balance read below cannot go stale before the adjustment posts.
            jdbc.sql("select id from account where id = :id and user_id = :userId for update")
                    .param("id", accountId).param("userId", user.id()).query(UUID.class).single();
            long ledger = jdbc.sql("select coalesce(sum(amount_minor), 0) from journal_line where account_id = :id")
                    .param("id", accountId).query(Long.class).single();
            long difference = Math.subtractExact(actualBalance.minor(), ledger);
            LocalDate today = user.today(clock);
            UUID adjustmentId = null;
            if (difference != 0) {
                adjustmentId = UUID.randomUUID();
                Money adjustment = new Money(account.currency(), difference);
                journal.post(new JournalWriter.Entry(adjustmentId, user.id(), TxnType.ADJUSTMENT, today,
                        null, "Balance adjustment", List.of(
                        Line.account(accountId, adjustment),
                        Line.system(SystemAccount.BALANCE_ADJUSTMENT, adjustment.negate()))));
            }
            jdbc.sql("""
                            insert into reconciliation (id, user_id, account_id, currency, reconciled_at, effective_date,
                                                        ledger_balance_minor, actual_balance_minor, adjustment_txn_id)
                            values (:id, :userId, :accountId, :currency, :at, :date, :ledger, :actual, :adjustmentId)
                            """)
                    .param("id", id).param("userId", user.id()).param("accountId", accountId)
                    .param("currency", account.currency())
                    .param("at", OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC))
                    .param("date", today).param("ledger", ledger).param("actual", actualBalance.minor())
                    .param("adjustmentId", adjustmentId)
                    .update();
        });
    }

    @Transactional(readOnly = true)
    public Reconciliation get(CurrentUser user, UUID id) {
        return jdbc.sql(SELECT + " where r.id = :id and r.user_id = :userId")
                .param("id", id).param("userId", user.id())
                .query((rs, n) -> map(rs))
                .optional()
                .orElseThrow(() -> ApiException.notFound("Reconciliation"));
    }

    /** Newest first. */
    @Transactional(readOnly = true)
    public List<Reconciliation> list(CurrentUser user, UUID accountId) {
        accounts.find(user, accountId).orElseThrow(() -> ApiException.notFound("Account"));
        return jdbc.sql(SELECT + " where r.account_id = :accountId and r.user_id = :userId"
                        + " order by r.reconciled_at desc, r.created_at desc")
                .param("accountId", accountId).param("userId", user.id())
                .query((rs, n) -> map(rs))
                .list();
    }

    private static final String SELECT = """
            select r.id, r.account_id, r.currency, r.reconciled_at, r.effective_date,
                   r.ledger_balance_minor, r.actual_balance_minor, r.adjustment_txn_id
            from reconciliation r
            """;

    private static Reconciliation map(java.sql.ResultSet rs) throws java.sql.SQLException {
        String currency = rs.getString("currency");
        long ledger = rs.getLong("ledger_balance_minor");
        long actual = rs.getLong("actual_balance_minor");
        return new Reconciliation(
                rs.getObject("id", UUID.class),
                rs.getObject("account_id", UUID.class),
                rs.getObject("reconciled_at", OffsetDateTime.class),
                rs.getObject("effective_date", LocalDate.class),
                new Money(currency, ledger),
                new Money(currency, actual),
                new Money(currency, actual - ledger),
                rs.getObject("adjustment_txn_id", UUID.class));
    }
}
