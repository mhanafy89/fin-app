package app.finapp;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

/**
 * Slice 3: reconciling manual balances (ADR 0008, PRD FR-002, Appendix A "Stale account balance").
 * "Now" is 2026-12-16T10:00Z (see {@link TestInfrastructure#NOW}).
 */
class ReconciliationAcceptanceTest extends ApiTestSupport {

    private static final String DEC = "2026-12-01";

    @Autowired JdbcClient jdbc;

    private ResultActions reconcile(String user, String key, String accountId, String amount, String currency)
            throws Exception {
        return postJson(user, "/api/accounts/%s/reconciliations".formatted(accountId), key,
                "{\"actualBalance\":{\"amount\":\"%s\",\"currency\":\"%s\"}}".formatted(amount, currency));
    }

    @Test
    void lowerActualBalancePostsANegativeAdjustmentThatIsNotSpending() throws Exception {
        String user = newSubject();
        String cash = createAccount(user, "Cash", "EGP", "1000.00");
        String food = createCategory(user, "Food");
        assign(user, DEC, food, "300.00", "EGP", false);
        postTransaction(user, key(), "EXPENSE", cash, "100.00", "EGP", "2026-12-10", food);

        var result = reconcile(user, key(), cash, "880.50", "EGP")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accountId").value(cash))
                .andExpect(jsonPath("$.ledgerBalance.amount").value("900.00"))
                .andExpect(jsonPath("$.actualBalance.amount").value("880.50"))
                .andExpect(jsonPath("$.adjustment.amount").value("-19.50"))
                .andExpect(jsonPath("$.effectiveDate").value("2026-12-16"))
                .andExpect(jsonPath("$.adjustmentTransactionId").isNotEmpty());
        String adjustmentId = JsonPath.read(result.andReturn().getResponse().getContentAsString(),
                "$.adjustmentTransactionId");

        getAs(user, "/api/accounts/" + cash)
                .andExpect(jsonPath("$.balance.amount").value("880.50"))
                .andExpect(jsonPath("$.stale").value(false))
                .andExpect(jsonPath("$.lastReconciledAt").value("2026-12-16T10:00:00Z"));
        // The adjustment reduces available to assign; category activity only shows real spending.
        getAs(user, "/api/budget/periods/" + DEC + "?currency=EGP")
                .andExpect(jsonPath("$.availableToAssign.amount").value("680.50"))
                .andExpect(jsonPath("$.categories[0].activity.amount").value("-100.00"))
                .andExpect(jsonPath("$.categories[0].available.amount").value("200.00"));
        // Never listed as income or expense.
        getAs(user, "/api/transactions/" + adjustmentId).andExpect(status().isNotFound());

        var lines = jdbc.sql("""
                        select coalesce(system_account, 'ACCOUNT') || ':' || amount_minor
                        from journal_line l join txn t on t.id = l.txn_id
                        where t.id = :id and t.type = 'ADJUSTMENT' order by line_no
                        """)
                .param("id", UUID.fromString(adjustmentId)).query(String.class).list();
        Assertions.assertThat(lines).containsExactly("ACCOUNT:-1950", "BALANCE_ADJUSTMENT:1950");
    }

    @Test
    void higherActualBalanceIncreasesAvailableToAssign() throws Exception {
        String user = newSubject();
        String bank = createAccount(user, "Bank", "SAR", "500.00");
        reconcile(user, key(), bank, "525.25", "SAR")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.adjustment.amount").value("25.25"));
        getAs(user, "/api/budget/periods/" + DEC + "?currency=SAR")
                .andExpect(jsonPath("$.availableToAssign.amount").value("525.25"));
    }

    @Test
    void matchingBalanceIsRecordedWithoutPostingAnything() throws Exception {
        String user = newSubject();
        String cash = createAccount(user, "Cash", "EGP", "250.00");
        reconcile(user, key(), cash, "250.00", "EGP")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.adjustment.amount").value("0.00"))
                .andExpect(jsonPath("$.adjustmentTransactionId").doesNotExist());
        long txns = jdbc.sql("""
                        select count(*) from txn t
                        where t.user_id = (select user_id from account where id = :account) and t.type = 'ADJUSTMENT'
                        """)
                .param("account", UUID.fromString(cash)).query(Long.class).single();
        Assertions.assertThat(txns).isZero();
        getAs(user, "/api/accounts/" + cash).andExpect(jsonPath("$.balance.amount").value("250.00"));
    }

    @Test
    void balancesOlderThanThirtyDaysAreStaleUntilReconciled() throws Exception {
        String user = newSubject();
        String cash = createAccount(user, "Cash", "EGP", "100.00");
        getAs(user, "/api/accounts/" + cash).andExpect(jsonPath("$.stale").value(false));

        jdbc.sql("update account set created_at = timestamptz '2026-11-15T09:59:59Z' where id = :id")
                .param("id", UUID.fromString(cash)).update();
        getAs(user, "/api/accounts/" + cash)
                .andExpect(jsonPath("$.stale").value(true))
                .andExpect(jsonPath("$.lastReconciledAt").value("2026-11-15T09:59:59Z"));
        getAs(user, "/api/accounts").andExpect(jsonPath("$[0].stale").value(true));

        reconcile(user, key(), cash, "100.00", "EGP").andExpect(status().isCreated());
        getAs(user, "/api/accounts/" + cash)
                .andExpect(jsonPath("$.stale").value(false))
                .andExpect(jsonPath("$.lastReconciledAt").value("2026-12-16T10:00:00Z"));
    }

    @Test
    void replayDoesNotAdjustTwiceAndANewReconciliationToTheSameBalanceAdjustsNothing() throws Exception {
        String user = newSubject();
        String cash = createAccount(user, "Cash", "EGP", "100.00");
        String k = key();
        String first = idOf(reconcile(user, k, cash, "90.00", "EGP").andExpect(status().isCreated()));
        reconcile(user, k, cash, "90.00", "EGP")
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.id").value(first))
                .andExpect(jsonPath("$.adjustment.amount").value("-10.00"));
        reconcile(user, k, cash, "80.00", "EGP")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
        reconcile(user, key(), cash, "90.00", "EGP")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.adjustment.amount").value("0.00"));
        getAs(user, "/api/accounts/" + cash).andExpect(jsonPath("$.balance.amount").value("90.00"));

        getAs(user, "/api/accounts/%s/reconciliations".formatted(cash))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].adjustment.amount").value("0.00"))
                .andExpect(jsonPath("$[1].id").value(first));
    }

    @Test
    void negativeActualBalanceIsAllowed() throws Exception {
        String user = newSubject();
        String bank = createAccount(user, "Bank", "USD", "10.00");
        reconcile(user, key(), bank, "-5.00", "USD")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.adjustment.amount").value("-15.00"));
        getAs(user, "/api/accounts/" + bank).andExpect(jsonPath("$.balance.amount").value("-5.00"));
    }

    @Test
    void rejectsInvalidReconciliations() throws Exception {
        String user = newSubject();
        String cash = createAccount(user, "Cash", "EGP", "100.00");
        reconcile(user, key(), cash, "100.00", "SAR")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("CURRENCY_MISMATCH"));
        reconcile(user, key(), cash, "99.999", "EGP")
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_PRECISION"));
        postJson(user, "/api/accounts/%s/reconciliations".formatted(cash), key(), "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        reconcile(user, key(), UUID.randomUUID().toString(), "1.00", "EGP").andExpect(status().isNotFound());
        getAs(user, "/api/accounts/" + cash).andExpect(jsonPath("$.balance.amount").value("100.00"));
    }

    @Test
    void usersCannotReconcileOrReadOthersAccounts() throws Exception {
        String alice = newSubject();
        String bob = newSubject();
        String aliceCash = createAccount(alice, "Cash", "EGP", "100.00");
        reconcile(alice, key(), aliceCash, "95.00", "EGP").andExpect(status().isCreated());

        reconcile(bob, key(), aliceCash, "0.00", "EGP").andExpect(status().isNotFound());
        getAs(bob, "/api/accounts/%s/reconciliations".formatted(aliceCash)).andExpect(status().isNotFound());
        getAs(alice, "/api/accounts/" + aliceCash).andExpect(jsonPath("$.balance.amount").value("95.00"));
    }
}
