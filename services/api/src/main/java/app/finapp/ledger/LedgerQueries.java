package app.finapp.ledger;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Read-only ledger aggregates for other modules (budgeting, later forecasting). Minor units. */
@Component
public class LedgerQueries {

    private final JdbcClient jdbc;

    public LedgerQueries(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Cash that can be assigned: opening balances, income and conversion principal (negative in
     * the source pool, positive in the destination pool, ADR 0007) posted to asset accounts in
     * {@code currency}, dated on or before {@code upTo}. Same-currency transfers net to zero and
     * are excluded; fees are separate expense transactions.
     */
    @Transactional(readOnly = true)
    public long inflowsToAssign(UUID userId, String currency, LocalDate upTo) {
        return jdbc.sql("""
                        select coalesce(sum(l.amount_minor), 0)
                        from journal_line l
                        join txn t on t.id = l.txn_id
                        join account a on a.id = l.account_id
                        where l.user_id = :userId and l.currency = :currency
                          and a.kind = 'ASSET'
                          and t.type in ('OPENING_BALANCE', 'INCOME', 'CONVERSION', 'ADJUSTMENT')
                          and t.effective_date <= :upTo
                        """)
                .param("userId", userId).param("currency", currency).param("upTo", upTo)
                .query(Long.class).single();
    }

    /** Spending per category (positive = money spent) for dates in [{@code from}, {@code to}]. */
    @Transactional(readOnly = true)
    public Map<UUID, Long> spendingByCategory(UUID userId, String currency, LocalDate from, LocalDate to) {
        return jdbc.sql("""
                        select l.category_id, sum(l.amount_minor) as spent
                        from journal_line l
                        join txn t on t.id = l.txn_id
                        where l.user_id = :userId and l.currency = :currency
                          and l.system_account = 'EXPENSE'
                          and t.effective_date between :from and :to
                        group by l.category_id
                        """)
                .param("userId", userId).param("currency", currency).param("from", from).param("to", to)
                .query((rs, n) -> Map.entry(rs.getObject("category_id", UUID.class), rs.getLong("spent")))
                .list().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    /** Sum of asset-account balances in {@code currency}. */
    @Transactional(readOnly = true)
    public long assetBalance(UUID userId, String currency) {
        return jdbc.sql("""
                        select coalesce(sum(l.amount_minor), 0)
                        from journal_line l
                        join account a on a.id = l.account_id
                        where l.user_id = :userId and l.currency = :currency and a.kind = 'ASSET'
                        """)
                .param("userId", userId).param("currency", currency)
                .query(Long.class).single();
    }
}
