package app.finapp.ledger;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import app.finapp.money.Money;

/**
 * Writes a transaction and its journal lines. Balance per currency is also enforced by a
 * deferred database constraint, so a bug here cannot commit an unbalanced entry.
 */
@Component
class JournalWriter {

    enum TxnType { OPENING_BALANCE, INCOME, EXPENSE, TRANSFER, CONVERSION, ADJUSTMENT }

    enum SystemAccount { OPENING_BALANCE_EQUITY, INCOME, EXPENSE, FX_CLEARING, BALANCE_ADJUSTMENT }

    /** One journal line: exactly one of {@code accountId} / {@code systemAccount} is set. */
    record Line(@Nullable UUID accountId, @Nullable SystemAccount systemAccount,
                @Nullable UUID categoryId, Money amount) {

        static Line account(UUID accountId, Money amount) {
            return new Line(accountId, null, null, amount);
        }

        static Line system(SystemAccount account, Money amount) {
            return new Line(null, account, null, amount);
        }

        static Line expense(UUID categoryId, Money amount) {
            return new Line(null, SystemAccount.EXPENSE, categoryId, amount);
        }
    }

    record Entry(UUID id, UUID userId, TxnType type, LocalDate effectiveDate,
                 @Nullable String payee, @Nullable String memo, List<Line> lines) {
    }

    private final JdbcClient jdbc;

    JournalWriter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    void post(Entry entry) {
        Map<String, Long> sums = entry.lines().stream().collect(Collectors.groupingBy(
                l -> l.amount().currency(), Collectors.reducing(0L, l -> l.amount().minor(), Math::addExact)));
        if (entry.lines().size() < 2 || sums.values().stream().anyMatch(sum -> sum != 0)) {
            throw new IllegalArgumentException("Unbalanced journal entry");
        }
        jdbc.sql("""
                        insert into txn (id, user_id, type, effective_date, payee, memo)
                        values (:id, :userId, :type, :date, :payee, :memo)
                        """)
                .param("id", entry.id()).param("userId", entry.userId()).param("type", entry.type().name())
                .param("date", entry.effectiveDate()).param("payee", entry.payee()).param("memo", entry.memo())
                .update();
        int lineNo = 1;
        for (Line line : entry.lines()) {
            jdbc.sql("""
                            insert into journal_line
                                (txn_id, user_id, line_no, account_id, system_account, category_id, currency, amount_minor)
                            values (:txnId, :userId, :lineNo, :accountId, :system, :categoryId, :currency, :amount)
                            """)
                    .param("txnId", entry.id()).param("userId", entry.userId()).param("lineNo", lineNo++)
                    .param("accountId", line.accountId())
                    .param("system", line.systemAccount() == null ? null : line.systemAccount().name())
                    .param("categoryId", line.categoryId())
                    .param("currency", line.amount().currency())
                    .param("amount", line.amount().minor())
                    .update();
        }
    }
}
