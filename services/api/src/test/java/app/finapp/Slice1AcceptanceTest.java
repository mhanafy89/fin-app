package app.finapp;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;

/**
 * Slice 1 acceptance criteria: record income, assign it, spend it (one user, EGP).
 * "Today" is 2026-12-16 (see {@link TestInfrastructure#NOW}).
 */
class Slice1AcceptanceTest extends ApiTestSupport {

    private static final String DEC = "2026-12-01";
    private static final String JAN = "2027-01-01";
    private static final String NOV = "2026-11-01";

    @Test
    void incomeAssignSpendFlow() throws Exception {
        String user = newSubject();

        // AC1: opening balance is cash to assign, and the account balance equals it.
        String wallet = createAccount(user, "Cash wallet", "EGP", "1000.00");
        getAs(user, "/api/accounts/" + wallet).andExpect(status().isOk())
                .andExpect(jsonPath("$.balance.amount").value("1000.00"))
                .andExpect(jsonPath("$.balance.currency").value("EGP"))
                .andExpect(jsonPath("$.kind").value("ASSET"));
        getAs(user, "/api/budget/periods/" + DEC + "?currency=EGP")
                .andExpect(jsonPath("$.availableToAssign.amount").value("1000.00"));

        // AC2: income raises available to assign.
        postTransaction(user, key(), "INCOME", wallet, "5000.00", "EGP", "2026-12-10", null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("INCOME"))
                .andExpect(jsonPath("$.amount.amount").value("5000.00"));
        getAs(user, "/api/budget/periods/" + DEC + "?currency=EGP")
                .andExpect(jsonPath("$.availableToAssign.amount").value("6000.00"));

        // AC3: assigning moves money from available to assign into the category.
        String groceries = createCategory(user, "Groceries");
        assign(user, DEC, groceries, "2000.00", "EGP", false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableToAssign.amount").value("4000.00"))
                .andExpect(jsonPath("$.categories[0].assigned.amount").value("2000.00"))
                .andExpect(jsonPath("$.categories[0].available.amount").value("2000.00"));

        // AC4: spending reduces the account and the category, not available to assign.
        postTransaction(user, key(), "EXPENSE", wallet, "350.50", "EGP", "2026-12-16", groceries)
                .andExpect(status().isCreated());
        getAs(user, "/api/accounts/" + wallet).andExpect(jsonPath("$.balance.amount").value("5649.50"));
        getAs(user, "/api/budget/periods/" + DEC + "?currency=EGP")
                .andExpect(jsonPath("$.availableToAssign.amount").value("4000.00"))
                .andExpect(jsonPath("$.categories[0].name").value("Groceries"))
                .andExpect(jsonPath("$.categories[0].assigned.amount").value("2000.00"))
                .andExpect(jsonPath("$.categories[0].activity.amount").value("-350.50"))
                .andExpect(jsonPath("$.categories[0].available.amount").value("1649.50"))
                .andExpect(jsonPath("$.totalAvailable.amount").value("1649.50"))
                .andExpect(jsonPath("$.editable").value(true));

        // Positive category balances carry into the next period; its own activity starts at zero.
        getAs(user, "/api/budget/periods/" + JAN + "?currency=EGP")
                .andExpect(jsonPath("$.categories[0].assigned.amount").value("0.00"))
                .andExpect(jsonPath("$.categories[0].activity.amount").value("0.00"))
                .andExpect(jsonPath("$.categories[0].available.amount").value("1649.50"));
    }

    @Test
    void overAssigningNeedsExplicitConfirmation() throws Exception {
        String user = newSubject();
        createAccount(user, "Bank", "EGP", "100.00");
        String rent = createCategory(user, "Rent");

        // AC5: rejected without confirmation, and nothing is recorded.
        assign(user, DEC, rent, "150.00", "EGP", false)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OVER_ASSIGN"))
                .andExpect(jsonPath("$.availableToAssign").value("100.00"));
        getAs(user, "/api/budget/periods/" + DEC + "?currency=EGP")
                .andExpect(jsonPath("$.categories[0].assigned.amount").value("0.00"));

        // With confirmation it is recorded and the deficit is visible, not hidden.
        assign(user, DEC, rent, "150.00", "EGP", true)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableToAssign.amount").value("-50.00"));

        // Lowering an assignment never needs confirmation.
        assign(user, DEC, rent, "20.00", "EGP", false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableToAssign.amount").value("80.00"));
    }

    @Test
    void futurePeriodAssignmentsReduceAvailableToAssignNow() throws Exception {
        String user = newSubject();
        createAccount(user, "Bank", "EGP", "500.00");
        String school = createCategory(user, "School fees");
        assign(user, JAN, school, "300.00", "EGP", false).andExpect(status().isOk());
        getAs(user, "/api/budget/periods/" + DEC + "?currency=EGP")
                .andExpect(jsonPath("$.availableToAssign.amount").value("200.00"));
        assign(user, DEC, school, "250.00", "EGP", false)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OVER_ASSIGN"));
    }

    @Test
    void pastPeriodsAreReadOnly() throws Exception {
        String user = newSubject();
        createAccount(user, "Bank", "EGP", "500.00");
        String food = createCategory(user, "Food");
        assign(user, NOV, food, "10.00", "EGP", false)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("PERIOD_CLOSED"));
        getAs(user, "/api/budget/periods/" + NOV + "?currency=EGP")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.editable").value(false));
    }

    @Test
    void replayingAnIdempotencyKeyReturnsTheOriginalTransaction() throws Exception {
        String user = newSubject();
        String wallet = createAccount(user, "Wallet", "EGP", null);
        String k = key();

        // AC6
        String firstId = idOf(postTransaction(user, k, "INCOME", wallet, "75.00", "EGP", "2026-12-15", null)
                .andExpect(status().isCreated()));
        postTransaction(user, k, "INCOME", wallet, "75.00", "EGP", "2026-12-15", null)
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.id").value(firstId));
        getAs(user, "/api/accounts/" + wallet).andExpect(jsonPath("$.balance.amount").value("75.00"));

        // Same key, different request: rejected, nothing posted.
        postTransaction(user, k, "INCOME", wallet, "80.00", "EGP", "2026-12-15", null)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
        getAs(user, "/api/accounts/" + wallet).andExpect(jsonPath("$.balance.amount").value("75.00"));
    }

    @Test
    void confirmOverAssignIsOptionalAndUnreadableBodiesGetACode() throws Exception {
        String user = newSubject();
        createAccount(user, "Bank", "EGP", "10.00");
        String food = createCategory(user, "Food");
        putJson(user, "/api/budget/periods/%s/categories/%s/assigned".formatted(DEC, food),
                "{\"amount\":{\"amount\":\"5.00\",\"currency\":\"EGP\"}}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableToAssign.amount").value("5.00"));
        putJson(user, "/api/budget/periods/%s/categories/%s/assigned".formatted(DEC, food), "{not json")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void createsRequireAnIdempotencyKey() throws Exception {
        String user = newSubject();
        postJson(user, "/api/categories", null, "{\"name\":\"Food\"}").andExpect(status().isBadRequest());
    }

    @Test
    void rejectsUnsupportedPrecisionAndInvalidAmounts() throws Exception {
        String user = newSubject();
        String wallet = createAccount(user, "Wallet", "EGP", null);

        // AC7
        postTransaction(user, key(), "INCOME", wallet, "10.555", "EGP", "2026-12-15", null)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_PRECISION"));
        postTransaction(user, key(), "INCOME", wallet, "0.00", "EGP", "2026-12-15", null)
                .andExpect(jsonPath("$.code").value("AMOUNT_NOT_POSITIVE"));
        postTransaction(user, key(), "INCOME", wallet, "-5.00", "EGP", "2026-12-15", null)
                .andExpect(jsonPath("$.code").value("AMOUNT_NOT_POSITIVE"));
        postTransaction(user, key(), "INCOME", wallet, "12.00", "SAR", "2026-12-15", null)
                .andExpect(jsonPath("$.code").value("CURRENCY_MISMATCH"));
        postTransaction(user, key(), "INCOME", wallet, "12.00", "AED", "2026-12-15", null)
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_CURRENCY"));
        getAs(user, "/api/accounts/" + wallet).andExpect(jsonPath("$.balance.amount").value("0.00"));
    }

    @Test
    void enforcesTransactionRules() throws Exception {
        String user = newSubject();
        String wallet = createAccount(user, "Wallet", "EGP", "100.00");
        String food = createCategory(user, "Food");

        postTransaction(user, key(), "INCOME", wallet, "1.00", "EGP", "2026-12-17", null)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("FUTURE_DATE"));
        postTransaction(user, key(), "EXPENSE", wallet, "1.00", "EGP", "2026-12-16", null)
                .andExpect(jsonPath("$.code").value("CATEGORY_REQUIRED"));
        postTransaction(user, key(), "INCOME", wallet, "1.00", "EGP", "2026-12-16", food)
                .andExpect(jsonPath("$.code").value("CATEGORY_NOT_ALLOWED"));
    }

    @Test
    void overspendingIsVisibleAsANegativeBalance() throws Exception {
        String user = newSubject();
        String wallet = createAccount(user, "Wallet", "EGP", "100.00");
        String food = createCategory(user, "Food");
        assign(user, DEC, food, "40.00", "EGP", false);
        postTransaction(user, key(), "EXPENSE", wallet, "65.00", "EGP", "2026-12-16", food)
                .andExpect(status().isCreated());
        getAs(user, "/api/budget/periods/" + DEC + "?currency=EGP")
                .andExpect(jsonPath("$.categories[0].available.amount").value("-25.00"))
                .andExpect(jsonPath("$.availableToAssign.amount").value("60.00"));
    }

    @Test
    void eachCurrencyHasItsOwnPool() throws Exception {
        String user = newSubject();
        createAccount(user, "EGP cash", "EGP", "1000.00");
        String sar = createAccount(user, "SAR bank", "SAR", "300.00");
        String family = createCategory(user, "Family support");
        assign(user, DEC, family, "250.00", "SAR", false).andExpect(status().isOk());
        postTransaction(user, key(), "EXPENSE", sar, "100.00", "SAR", "2026-12-16", family);

        getAs(user, "/api/budget/periods/" + DEC + "?currency=SAR")
                .andExpect(jsonPath("$.availableToAssign.amount").value("50.00"))
                .andExpect(jsonPath("$.categories[0].available.amount").value("150.00"));
        getAs(user, "/api/budget/periods/" + DEC + "?currency=EGP")
                .andExpect(jsonPath("$.availableToAssign.amount").value("1000.00"))
                .andExpect(jsonPath("$.categories[0].available.amount").value("0.00"));
    }

    @Test
    void usersCannotSeeOrUseEachOthersData() throws Exception {
        String alice = newSubject();
        String bob = newSubject();
        String aliceWallet = createAccount(alice, "Alice wallet", "EGP", "100.00");
        String aliceFood = createCategory(alice, "Food");
        String aliceIncome = idOf(postTransaction(alice, key(), "INCOME", aliceWallet, "5.00", "EGP", "2026-12-16", null));

        // AC9
        getAs(bob, "/api/accounts/" + aliceWallet).andExpect(status().isNotFound());
        getAs(bob, "/api/categories/" + aliceFood).andExpect(status().isNotFound());
        getAs(bob, "/api/transactions/" + aliceIncome).andExpect(status().isNotFound());
        getAs(bob, "/api/accounts").andExpect(jsonPath("$.length()").value(0));
        postTransaction(bob, key(), "INCOME", aliceWallet, "5.00", "EGP", "2026-12-16", null)
                .andExpect(status().isNotFound());
        String bobWallet = createAccount(bob, "Bob wallet", "EGP", "10.00");
        postTransaction(bob, key(), "EXPENSE", bobWallet, "5.00", "EGP", "2026-12-16", aliceFood)
                .andExpect(status().isNotFound());
        assign(bob, DEC, aliceFood, "1.00", "EGP", true).andExpect(status().isNotFound());
        getAs(alice, "/api/accounts/" + aliceWallet).andExpect(jsonPath("$.balance.amount").value("105.00"));
    }

    @Test
    void unauthenticatedRequestsAreRejected() throws Exception {
        mvc.perform(get("/api/accounts")).andExpect(status().isUnauthorized());
    }

    @Test
    void duplicateCategoryNamesAreRejected() throws Exception {
        String user = newSubject();
        createCategory(user, "Food");
        postJson(user, "/api/categories", key(), "{\"name\":\"food\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_CATEGORY"));
    }
}
