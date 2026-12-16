package app.finapp.ledger;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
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
import app.finapp.money.CurrencyRegistry;
import app.finapp.money.Money;

/**
 * Own-account transfers and FX conversions (ADR 0007, PRD §7.2). Both native amounts are the
 * facts; the executed rate is derived from them. A fee is a separate, linked expense.
 */
@Service
public class TransferService {

    public enum Kind { TRANSFER, CONVERSION }

    public enum FeeSide { SOURCE, DESTINATION }

    public record NewFee(FeeSide chargedTo, Money amount, UUID categoryId) {
    }

    public record NewTransfer(UUID sourceAccountId, Money sourceAmount, UUID destinationAccountId,
                              Money destinationAmount, @Nullable NewFee fee, LocalDate effectiveDate,
                              @Nullable String memo, boolean confirmOverAssign) {
    }

    public record Fee(UUID transactionId, UUID accountId, Money amount, UUID categoryId) {
    }

    public record Transfer(UUID id, Kind kind, LocalDate effectiveDate, UUID sourceAccountId, Money sourceAmount,
                           UUID destinationAccountId, Money destinationAmount, BigDecimal rate,
                           String rateSource, @Nullable Fee fee, @Nullable String memo, OffsetDateTime createdAt) {
    }

    /** Scale of the stored executed rate (matches {@code NUMERIC(30,12)}). */
    static final int RATE_SCALE = 12;

    private final JdbcClient jdbc;
    private final IdempotencyService idempotency;
    private final JournalWriter journal;
    private final AccountService accounts;
    private final TransactionService transactions;
    private final CurrencyRegistry currencies;
    private final PoolGuard poolGuard;

    public TransferService(JdbcClient jdbc, IdempotencyService idempotency, JournalWriter journal,
                           AccountService accounts, TransactionService transactions,
                           CurrencyRegistry currencies, PoolGuard poolGuard) {
        this.jdbc = jdbc;
        this.idempotency = idempotency;
        this.journal = journal;
        this.accounts = accounts;
        this.transactions = transactions;
        this.currencies = currencies;
        this.poolGuard = poolGuard;
    }

    @Transactional
    public IdempotencyService.Outcome create(CurrentUser user, String idempotencyKey, NewTransfer request) {
        transactions.validateDate(user, request.effectiveDate());
        if (request.sourceAccountId().equals(request.destinationAccountId())) {
            throw ApiException.unprocessable("SAME_ACCOUNT", "Source and destination accounts must differ");
        }
        var source = accounts.find(user, request.sourceAccountId())
                .orElseThrow(() -> ApiException.notFound("Source account"));
        var destination = accounts.find(user, request.destinationAccountId())
                .orElseThrow(() -> ApiException.notFound("Destination account"));
        Money sent = request.sourceAmount();
        Money received = request.destinationAmount();
        requireAccountCurrency(sent, source.currency(), "Source");
        requireAccountCurrency(received, destination.currency(), "Destination");
        requirePositive(sent);
        requirePositive(received);

        Kind kind = sent.currency().equals(received.currency()) ? Kind.TRANSFER : Kind.CONVERSION;
        if (kind == Kind.TRANSFER && sent.minor() != received.minor()) {
            throw ApiException.unprocessable("AMOUNT_MISMATCH",
                    "A same-currency transfer moves the same amount; record any fee separately");
        }

        NewFee fee = request.fee();
        UUID feeAccountId = null;
        if (fee != null) {
            feeAccountId = fee.chargedTo() == FeeSide.SOURCE ? source.id() : destination.id();
            String feeAccountCurrency = fee.chargedTo() == FeeSide.SOURCE ? source.currency() : destination.currency();
            requireAccountCurrency(fee.amount(), feeAccountCurrency, "Fee");
            requirePositive(fee.amount());
        }

        BigDecimal rate = executedRate(sent, received);
        String memo = request.memo() == null || request.memo().isBlank() ? null : request.memo().strip();
        String fingerprint = String.join("|", source.id().toString(), sent.currency(), Long.toString(sent.minor()),
                destination.id().toString(), received.currency(), Long.toString(received.minor()),
                request.effectiveDate().toString(), Objects.toString(memo, ""),
                fee == null ? "" : fee.chargedTo() + ":" + fee.amount().minor() + ":" + fee.categoryId());
        UUID resolvedFeeAccount = feeAccountId;

        return idempotency.execute(user.id(), "transfer.create", idempotencyKey, fingerprint, id -> {
            if (kind == Kind.CONVERSION) {
                // Principal leaves the source pool's available to assign (ADR 0007, rule 5).
                poolGuard.checkOutflow(user, sent, request.confirmOverAssign());
            }
            List<Line> lines = kind == Kind.TRANSFER
                    ? List.of(Line.account(source.id(), sent.negate()), Line.account(destination.id(), received))
                    : List.of(
                            Line.account(source.id(), sent.negate()),
                            Line.system(SystemAccount.FX_CLEARING, sent),
                            Line.account(destination.id(), received),
                            Line.system(SystemAccount.FX_CLEARING, received.negate()));
            journal.post(new JournalWriter.Entry(id, user.id(), TxnType.valueOf(kind.name()),
                    request.effectiveDate(), null, memo, lines));

            UUID feeTxnId = null;
            if (fee != null) {
                feeTxnId = UUID.randomUUID();
                transactions.postExpense(user, feeTxnId, resolvedFeeAccount, fee.amount(), fee.categoryId(),
                        request.effectiveDate(), "Fee");
            }
            jdbc.sql("""
                            insert into transfer_detail
                                (txn_id, user_id, source_account_id, source_currency, source_amount_minor,
                                 destination_account_id, destination_currency, destination_amount_minor,
                                 rate, rate_source, fee_txn_id)
                            values (:id, :userId, :src, :srcCur, :srcAmt, :dst, :dstCur, :dstAmt, :rate, 'EXECUTED', :fee)
                            """)
                    .param("id", id).param("userId", user.id())
                    .param("src", source.id()).param("srcCur", sent.currency()).param("srcAmt", sent.minor())
                    .param("dst", destination.id()).param("dstCur", received.currency()).param("dstAmt", received.minor())
                    .param("rate", rate).param("fee", feeTxnId)
                    .update();
        });
    }

    @Transactional(readOnly = true)
    public Transfer get(CurrentUser user, UUID id) {
        return jdbc.sql("""
                        select t.id, t.type, t.effective_date, t.memo, t.created_at,
                               d.source_account_id, d.source_currency, d.source_amount_minor,
                               d.destination_account_id, d.destination_currency, d.destination_amount_minor,
                               d.rate, d.rate_source, d.fee_txn_id,
                               fa.account_id as fee_account_id, fa.currency as fee_currency,
                               -fa.amount_minor as fee_amount_minor, fe.category_id as fee_category_id
                        from txn t
                        join transfer_detail d on d.txn_id = t.id
                        left join journal_line fa on fa.txn_id = d.fee_txn_id and fa.account_id is not null
                        left join journal_line fe on fe.txn_id = d.fee_txn_id and fe.system_account = 'EXPENSE'
                        where t.id = :id and t.user_id = :userId
                        """)
                .param("id", id).param("userId", user.id())
                .query((rs, n) -> {
                    UUID feeTxn = rs.getObject("fee_txn_id", UUID.class);
                    Fee fee = feeTxn == null ? null : new Fee(feeTxn, rs.getObject("fee_account_id", UUID.class),
                            new Money(rs.getString("fee_currency"), rs.getLong("fee_amount_minor")),
                            rs.getObject("fee_category_id", UUID.class));
                    return new Transfer(
                            rs.getObject("id", UUID.class),
                            Kind.valueOf(rs.getString("type")),
                            rs.getObject("effective_date", LocalDate.class),
                            rs.getObject("source_account_id", UUID.class),
                            new Money(rs.getString("source_currency"), rs.getLong("source_amount_minor")),
                            rs.getObject("destination_account_id", UUID.class),
                            new Money(rs.getString("destination_currency"), rs.getLong("destination_amount_minor")),
                            rs.getBigDecimal("rate"),
                            rs.getString("rate_source"),
                            fee,
                            rs.getString("memo"),
                            rs.getObject("created_at", OffsetDateTime.class));
                })
                .optional()
                .orElseThrow(() -> ApiException.notFound("Transfer"));
    }

    /** Destination ÷ source in major units, half-even at {@link #RATE_SCALE} places. */
    BigDecimal executedRate(Money sent, Money received) {
        BigDecimal src = BigDecimal.valueOf(sent.minor(), currencies.requireExponent(sent.currency()));
        BigDecimal dst = BigDecimal.valueOf(received.minor(), currencies.requireExponent(received.currency()));
        return dst.divide(src, RATE_SCALE, RoundingMode.HALF_EVEN);
    }

    private static void requireAccountCurrency(Money amount, String accountCurrency, String which) {
        if (!amount.currency().equals(accountCurrency)) {
            throw ApiException.unprocessable("CURRENCY_MISMATCH",
                    which + " amount currency " + amount.currency() + " does not match account currency " + accountCurrency);
        }
    }

    private static void requirePositive(Money amount) {
        if (amount.minor() <= 0) {
            throw ApiException.unprocessable("AMOUNT_NOT_POSITIVE", "Amounts must be greater than zero");
        }
    }
}
