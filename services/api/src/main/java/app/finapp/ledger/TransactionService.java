package app.finapp.ledger;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import app.finapp.category.CategoryService;
import app.finapp.common.ApiException;
import app.finapp.common.IdempotencyService;
import app.finapp.identity.CurrentUser;
import app.finapp.ledger.JournalWriter.Line;
import app.finapp.ledger.JournalWriter.SystemAccount;
import app.finapp.ledger.JournalWriter.TxnType;
import app.finapp.money.Money;

/** Income and expense entry (PRD FR-003; slice 1 subset). */
@Service
public class TransactionService {

    public enum EntryType { INCOME, EXPENSE }

    public record NewTransaction(EntryType type, UUID accountId, Money amount, LocalDate effectiveDate,
                                 @Nullable UUID categoryId, @Nullable String payee, @Nullable String memo) {
    }

    public record Transaction(UUID id, String type, String status, LocalDate effectiveDate, UUID accountId,
                              Money amount, @Nullable UUID categoryId, @Nullable String payee,
                              @Nullable String memo, OffsetDateTime createdAt) {
    }

    private static final LocalDate EARLIEST_DATE = LocalDate.of(2000, 1, 1);

    private final JdbcClient jdbc;
    private final IdempotencyService idempotency;
    private final JournalWriter journal;
    private final AccountService accounts;
    private final CategoryService categories;
    private final Clock clock;

    public TransactionService(JdbcClient jdbc, IdempotencyService idempotency, JournalWriter journal,
                              AccountService accounts, CategoryService categories, Clock clock) {
        this.jdbc = jdbc;
        this.idempotency = idempotency;
        this.journal = journal;
        this.accounts = accounts;
        this.categories = categories;
        this.clock = clock;
    }

    @Transactional
    public IdempotencyService.Outcome create(CurrentUser user, String idempotencyKey, NewTransaction request) {
        var account = accounts.find(user, request.accountId())
                .orElseThrow(() -> ApiException.notFound("Account"));
        Money amount = request.amount();
        if (!amount.currency().equals(account.currency())) {
            throw ApiException.unprocessable("CURRENCY_MISMATCH",
                    "Amount currency " + amount.currency() + " does not match account currency " + account.currency());
        }
        if (amount.minor() <= 0) {
            throw ApiException.unprocessable("AMOUNT_NOT_POSITIVE", "Amount must be greater than zero");
        }
        // Expected or scheduled money belongs to the forecast, not the ledger (PRD §7.3).
        if (request.effectiveDate().isAfter(user.today(clock))) {
            throw ApiException.unprocessable("FUTURE_DATE",
                    "Transaction date cannot be in the future; scheduled items belong to the forecast");
        }
        if (request.effectiveDate().isBefore(EARLIEST_DATE)) {
            throw ApiException.unprocessable("DATE_OUT_OF_RANGE", "Transaction date is too far in the past");
        }
        switch (request.type()) {
            case EXPENSE -> {
                if (request.categoryId() == null) {
                    throw ApiException.unprocessable("CATEGORY_REQUIRED", "An expense needs a category");
                }
                categories.get(user, request.categoryId());
            }
            case INCOME -> {
                if (request.categoryId() != null) {
                    throw ApiException.unprocessable("CATEGORY_NOT_ALLOWED",
                            "Income is assigned through the budget, not categorized");
                }
            }
        }
        String payee = blankToNull(request.payee());
        String memo = blankToNull(request.memo());
        String fingerprint = String.join("|", request.type().name(), request.accountId().toString(),
                amount.currency(), Long.toString(amount.minor()), request.effectiveDate().toString(),
                Objects.toString(request.categoryId(), ""), Objects.toString(payee, ""), Objects.toString(memo, ""));

        return idempotency.execute(user.id(), "transaction.create", idempotencyKey, fingerprint, id -> {
            List<Line> lines = switch (request.type()) {
                case INCOME -> List.of(
                        Line.account(account.id(), amount),
                        Line.system(SystemAccount.INCOME, amount.negate()));
                case EXPENSE -> List.of(
                        Line.account(account.id(), amount.negate()),
                        Line.expense(request.categoryId(), amount));
            };
            journal.post(new JournalWriter.Entry(id, user.id(), TxnType.valueOf(request.type().name()),
                    request.effectiveDate(), payee, memo, lines));
        });
    }

    /** Reads a transaction as seen from its user-account line. */
    @Transactional(readOnly = true)
    public Transaction get(CurrentUser user, UUID id) {
        return jdbc.sql("""
                        select t.id, t.type, t.status, t.effective_date, t.payee, t.memo, t.created_at,
                               acct.account_id, acct.currency, acct.amount_minor,
                               (select l.category_id from journal_line l
                                 where l.txn_id = t.id and l.category_id is not null limit 1) as category_id
                        from txn t
                        join journal_line acct on acct.txn_id = t.id and acct.account_id is not null
                        where t.id = :id and t.user_id = :userId
                        """)
                .param("id", id).param("userId", user.id())
                .query((rs, n) -> new Transaction(
                        rs.getObject("id", UUID.class),
                        rs.getString("type"),
                        rs.getString("status"),
                        rs.getObject("effective_date", LocalDate.class),
                        rs.getObject("account_id", UUID.class),
                        new Money(rs.getString("currency"), Math.abs(rs.getLong("amount_minor"))),
                        rs.getObject("category_id", UUID.class),
                        rs.getString("payee"),
                        rs.getString("memo"),
                        rs.getObject("created_at", OffsetDateTime.class)))
                .optional()
                .orElseThrow(() -> ApiException.notFound("Transaction"));
    }

    private static @Nullable String blankToNull(@Nullable String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
