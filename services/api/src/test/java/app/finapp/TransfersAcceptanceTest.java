package app.finapp;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.jayway.jsonpath.JsonPath;

/**
 * Slice 2: own-account transfers and FX conversions (ADR 0007, PRD Appendix A).
 * "Today" is 2026-12-16 (see {@link TestInfrastructure#NOW}).
 */
class TransfersAcceptanceTest extends ApiTestSupport {

    private static final String DEC = "2026-12-01";

    @Autowired JdbcClient jdbc;

    @Test
    void sameCurrencyTransferMovesMoneyWithoutIncomeSpendingOrBudgetEffect() throws Exception {
        String user = newSubject();
        String bank = createAccount(user, "Bank", "EGP", "1000.00");
        String wallet = createAccount(user, "Wallet", "EGP", null);
        String food = createCategory(user, "Food");
        assign(user, DEC, food, "200.00", "EGP", false);

        postTransfer(user, key(), bank, "300.00", "EGP", wallet, "300.00", "EGP", null, false)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.kind").value("TRANSFER"))
                .andExpect(jsonPath("$.rate").value("1.000000000000"))
                .andExpect(jsonPath("$.fee").doesNotExist());

        getAs(user, "/api/accounts/" + bank).andExpect(jsonPath("$.balance.amount").value("700.00"));
        getAs(user, "/api/accounts/" + wallet).andExpect(jsonPath("$.balance.amount").value("300.00"));
        getAs(user, "/api/budget/periods/" + DEC + "?currency=EGP")
                .andExpect(jsonPath("$.availableToAssign.amount").value("800.00"))
                .andExpect(jsonPath("$.categories[0].activity.amount").value("0.00"))
                .andExpect(jsonPath("$.categories[0].available.amount").value("200.00"));
    }

    @Test
    void sameCurrencyTransferNeedsEqualAmounts() throws Exception {
        String user = newSubject();
        String a = createAccount(user, "A", "EGP", "100.00");
        String b = createAccount(user, "B", "EGP", null);
        postTransfer(user, key(), a, "50.00", "EGP", b, "49.00", "EGP", null, false)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("AMOUNT_MISMATCH"));
    }

    @Test
    void conversionWithFeeKeepsBothNativeAmountsAndCategorizesTheFeeOnce() throws Exception {
        String user = newSubject();
        String sar = createAccount(user, "SAR bank", "SAR", "1000.00");
        String egp = createAccount(user, "EGP bank", "EGP", null);
        String fees = createCategory(user, "Bank fees");
        assign(user, DEC, fees, "10.00", "SAR", false);

        var created = postTransfer(user, key(), sar, "400.00", "SAR", egp, "5280.00", "EGP",
                fee("SOURCE", "10.00", "SAR", fees), false)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.kind").value("CONVERSION"))
                .andExpect(jsonPath("$.sourceAmount.amount").value("400.00"))
                .andExpect(jsonPath("$.sourceAmount.currency").value("SAR"))
                .andExpect(jsonPath("$.destinationAmount.amount").value("5280.00"))
                .andExpect(jsonPath("$.destinationAmount.currency").value("EGP"))
                .andExpect(jsonPath("$.rate").value("13.200000000000"))
                .andExpect(jsonPath("$.rateSource").value("EXECUTED"))
                .andExpect(jsonPath("$.fee.amount.amount").value("10.00"))
                .andExpect(jsonPath("$.fee.accountId").value(sar))
                .andExpect(jsonPath("$.fee.categoryId").value(fees));
        String feeTxn = JsonPath.read(created.andReturn().getResponse().getContentAsString(), "$.fee.transactionId");

        // Principal is neither income nor spending; the fee is one categorized expense.
        getAs(user, "/api/accounts/" + sar).andExpect(jsonPath("$.balance.amount").value("590.00"));
        getAs(user, "/api/accounts/" + egp).andExpect(jsonPath("$.balance.amount").value("5280.00"));
        getAs(user, "/api/transactions/" + feeTxn)
                .andExpect(jsonPath("$.type").value("EXPENSE"))
                .andExpect(jsonPath("$.amount.amount").value("10.00"))
                .andExpect(jsonPath("$.categoryId").value(fees));
        getAs(user, "/api/budget/periods/" + DEC + "?currency=SAR")
                .andExpect(jsonPath("$.availableToAssign.amount").value("590.00"))
                .andExpect(jsonPath("$.categories[0].activity.amount").value("-10.00"))
                .andExpect(jsonPath("$.categories[0].available.amount").value("0.00"));
        getAs(user, "/api/budget/periods/" + DEC + "?currency=EGP")
                .andExpect(jsonPath("$.availableToAssign.amount").value("5280.00"))
                .andExpect(jsonPath("$.categories[0].activity.amount").value("0.00"));
    }

    @Test
    void feeCanBeChargedToTheDestinationAccount() throws Exception {
        String user = newSubject();
        String usd = createAccount(user, "USD", "USD", "100.00");
        String sar = createAccount(user, "SAR", "SAR", null);
        String fees = createCategory(user, "Fees");
        postTransfer(user, key(), usd, "100.00", "USD", sar, "375.00", "SAR", fee("DESTINATION", "5.00", "SAR", fees), false)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fee.accountId").value(sar));
        getAs(user, "/api/accounts/" + sar).andExpect(jsonPath("$.balance.amount").value("370.00"));
        getAs(user, "/api/budget/periods/" + DEC + "?currency=SAR")
                .andExpect(jsonPath("$.availableToAssign.amount").value("375.00"))
                .andExpect(jsonPath("$.categories[0].available.amount").value("-5.00"));
    }

    @Test
    void convertingAssignedMoneyNeedsConfirmationAndNothingPostsWithoutIt() throws Exception {
        String user = newSubject();
        String sar = createAccount(user, "SAR", "SAR", "100.00");
        String egp = createAccount(user, "EGP", "EGP", null);
        String rent = createCategory(user, "Rent");
        assign(user, DEC, rent, "100.00", "SAR", false);

        postTransfer(user, key(), sar, "50.00", "SAR", egp, "660.00", "EGP", null, false)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OVER_ASSIGN"))
                .andExpect(jsonPath("$.availableToAssign").value("0.00"));
        getAs(user, "/api/accounts/" + sar).andExpect(jsonPath("$.balance.amount").value("100.00"));
        getAs(user, "/api/accounts/" + egp).andExpect(jsonPath("$.balance.amount").value("0.00"));

        postTransfer(user, key(), sar, "50.00", "SAR", egp, "660.00", "EGP", null, true)
                .andExpect(status().isCreated());
        getAs(user, "/api/budget/periods/" + DEC + "?currency=SAR")
                .andExpect(jsonPath("$.availableToAssign.amount").value("-50.00"));
    }

    @Test
    void storesTheExecutedRateToTwelvePlacesWhileAmountsStayExact() throws Exception {
        String user = newSubject();
        String sar = createAccount(user, "SAR", "SAR", "3.00");
        String usd = createAccount(user, "USD", "USD", null);
        postTransfer(user, key(), sar, "3.00", "SAR", usd, "1.00", "USD", null, false)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rate").value("0.333333333333"))
                .andExpect(jsonPath("$.destinationAmount.amount").value("1.00"));
    }

    @Test
    void conversionJournalBalancesEachCurrencyThroughFxClearing() throws Exception {
        String user = newSubject();
        String sar = createAccount(user, "SAR", "SAR", "100.00");
        String egp = createAccount(user, "EGP", "EGP", null);
        String id = idOf(postTransfer(user, key(), sar, "100.00", "SAR", egp, "1320.00", "EGP", null, false));

        var lines = jdbc.sql("""
                        select coalesce(system_account, 'ACCOUNT') || ':' || currency || ':' || amount_minor
                        from journal_line where txn_id = :id order by line_no
                        """)
                .param("id", java.util.UUID.fromString(id)).query(String.class).list();
        org.assertj.core.api.Assertions.assertThat(lines).containsExactly(
                "ACCOUNT:SAR:-10000", "FX_CLEARING:SAR:10000", "ACCOUNT:EGP:132000", "FX_CLEARING:EGP:-132000");
    }

    @Test
    void replayingATransferDoesNotPostItOrItsFeeTwice() throws Exception {
        String user = newSubject();
        String sar = createAccount(user, "SAR", "SAR", "500.00");
        String egp = createAccount(user, "EGP", "EGP", null);
        String fees = createCategory(user, "Fees");
        String k = key();
        String first = idOf(postTransfer(user, k, sar, "100.00", "SAR", egp, "1320.00", "EGP",
                fee("SOURCE", "2.00", "SAR", fees), false).andExpect(status().isCreated()));
        postTransfer(user, k, sar, "100.00", "SAR", egp, "1320.00", "EGP", fee("SOURCE", "2.00", "SAR", fees), false)
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.id").value(first));
        getAs(user, "/api/accounts/" + sar).andExpect(jsonPath("$.balance.amount").value("398.00"));
        getAs(user, "/api/accounts/" + egp).andExpect(jsonPath("$.balance.amount").value("1320.00"));
    }

    @Test
    void rejectsInvalidTransfers() throws Exception {
        String user = newSubject();
        String sar = createAccount(user, "SAR", "SAR", "500.00");
        String egp = createAccount(user, "EGP", "EGP", null);
        String fees = createCategory(user, "Fees");

        postTransfer(user, key(), sar, "1.00", "SAR", sar, "1.00", "SAR", null, false)
                .andExpect(jsonPath("$.code").value("SAME_ACCOUNT"));
        postTransfer(user, key(), sar, "1.00", "EGP", egp, "1.00", "EGP", null, false)
                .andExpect(jsonPath("$.code").value("CURRENCY_MISMATCH"));
        postTransfer(user, key(), sar, "1.00", "SAR", egp, "13.20", "EGP", fee("SOURCE", "1.00", "EGP", fees), false)
                .andExpect(jsonPath("$.code").value("CURRENCY_MISMATCH"));
        postTransfer(user, key(), sar, "0.00", "SAR", egp, "13.20", "EGP", null, false)
                .andExpect(jsonPath("$.code").value("AMOUNT_NOT_POSITIVE"));
        postTransfer(user, key(), sar, "1.005", "SAR", egp, "13.20", "EGP", null, false)
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_PRECISION"));
        postJson(user, "/api/transfers", key(), """
                {"sourceAccountId":"%s","sourceAmount":{"amount":"1.00","currency":"SAR"},
                 "destinationAccountId":"%s","destinationAmount":{"amount":"13.20","currency":"EGP"},
                 "effectiveDate":"2026-12-17"}
                """.formatted(sar, egp))
                .andExpect(jsonPath("$.code").value("FUTURE_DATE"));
        getAs(user, "/api/accounts/" + sar).andExpect(jsonPath("$.balance.amount").value("500.00"));
    }

    @Test
    void transfersAreNotReturnedAsIncomeOrExpense() throws Exception {
        String user = newSubject();
        String a = createAccount(user, "A", "EGP", "10.00");
        String b = createAccount(user, "B", "EGP", null);
        String id = idOf(postTransfer(user, key(), a, "5.00", "EGP", b, "5.00", "EGP", null, false));
        getAs(user, "/api/transactions/" + id).andExpect(status().isNotFound());
        getAs(user, "/api/transfers/" + id).andExpect(status().isOk());
    }

    @Test
    void usersCannotTransferToFromOrViewOthersAccounts() throws Exception {
        String alice = newSubject();
        String bob = newSubject();
        String aliceA = createAccount(alice, "A", "EGP", "100.00");
        String aliceB = createAccount(alice, "B", "EGP", null);
        String bobA = createAccount(bob, "Bob", "EGP", "100.00");
        String aliceTransfer = idOf(postTransfer(alice, key(), aliceA, "10.00", "EGP", aliceB, "10.00", "EGP", null, false));

        postTransfer(bob, key(), aliceA, "10.00", "EGP", bobA, "10.00", "EGP", null, false)
                .andExpect(status().isNotFound());
        postTransfer(bob, key(), bobA, "10.00", "EGP", aliceA, "10.00", "EGP", null, false)
                .andExpect(status().isNotFound());
        getAs(bob, "/api/transfers/" + aliceTransfer).andExpect(status().isNotFound());
        getAs(alice, "/api/accounts/" + aliceA).andExpect(jsonPath("$.balance.amount").value("90.00"));
        getAs(bob, "/api/accounts/" + bobA).andExpect(jsonPath("$.balance.amount").value("100.00"));
    }
}
