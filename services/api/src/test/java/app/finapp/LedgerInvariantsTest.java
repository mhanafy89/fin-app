package app.finapp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import app.finapp.budgeting.BudgetService;
import app.finapp.category.CategoryService;
import app.finapp.common.ApiException;
import app.finapp.identity.CurrentUser;
import app.finapp.ledger.AccountService;
import app.finapp.ledger.AccountService.AccountType;
import app.finapp.ledger.LedgerQueries;
import app.finapp.ledger.ReconciliationService;
import app.finapp.ledger.TransactionService;
import app.finapp.ledger.TransactionService.EntryType;
import app.finapp.ledger.TransferService;
import app.finapp.ledger.TransferService.FeeSide;
import app.finapp.money.Money;

/**
 * Randomized, seeded reconciliation checks (PRD NFR-01) against real PostgreSQL. Each seed runs a
 * random sequence of account, income, expense, assignment, transfer, conversion and reconciliation operations, tracks an independent
 * in-memory model, and checks the ledger and budget invariants after every step.
 */
@SpringBootTest
@Import(TestInfrastructure.class)
class LedgerInvariantsTest {

    private static final List<String> CURRENCIES = List.of("EGP", "SAR", "USD");
    private static final LocalDate DEC = LocalDate.of(2026, 12, 1);
    private static final LocalDate JAN = LocalDate.of(2027, 1, 1);
    private static final LocalDate FEB = LocalDate.of(2027, 2, 1);

    @Autowired AccountService accounts;
    @Autowired TransactionService transactions;
    @Autowired TransferService transfers;
    @Autowired ReconciliationService reconciliations;
    @Autowired CategoryService categories;
    @Autowired BudgetService budget;
    @Autowired LedgerQueries ledger;
    @Autowired JdbcClient jdbc;

    private record Acct(UUID id, String currency) {
    }

    @ParameterizedTest
    @ValueSource(longs = {1L, 2L, 3L, 42L, 2026L, 20261216L, 777L, 31337L})
    void invariantsHoldForRandomOperationSequences(long seed) {
        Random random = new Random(seed);
        CurrentUser user = newUser();

        List<Acct> accts = new ArrayList<>();
        List<UUID> cats = new ArrayList<>();
        Map<UUID, Long> modelBalance = new HashMap<>();
        Map<String, Long> modelInflows = new HashMap<>();
        Map<String, Long> modelAssignedTotal = new HashMap<>();
        Map<String, Long> modelAssigned = new HashMap<>(); // key: category|period|currency

        for (int i = 0; i < 3; i++) {
            cats.add(categories.create(user, key(), "Category " + seed + "-" + i).resourceId());
        }

        for (int step = 0; step < 60; step++) {
            int op = accts.isEmpty() ? 0 : random.nextInt(14);
            if (op == 0) {
                String currency = CURRENCIES.get(random.nextInt(CURRENCIES.size()));
                long opening = random.nextInt(4) == 0 ? 0 : random.nextLong(-5_000, 500_000);
                UUID id = accounts.create(user, key(), new AccountService.NewAccount(
                        "Account " + step, AccountType.values()[random.nextInt(4)], currency,
                        new Money(currency, opening), LocalDate.of(2026, 12, 1 + random.nextInt(16)))).resourceId();
                accts.add(new Acct(id, currency));
                modelBalance.put(id, opening);
                modelInflows.merge(currency, opening, Long::sum);
            } else if (op <= 3) {
                Acct a = accts.get(random.nextInt(accts.size()));
                long amount = random.nextLong(1, 300_000);
                transactions.create(user, key(), new TransactionService.NewTransaction(EntryType.INCOME, a.id(),
                        new Money(a.currency(), amount), randomPastDate(random), null, null, null));
                modelBalance.merge(a.id(), amount, Long::sum);
                modelInflows.merge(a.currency(), amount, Long::sum);
            } else if (op <= 6) {
                Acct a = accts.get(random.nextInt(accts.size()));
                long amount = random.nextLong(1, 200_000);
                transactions.create(user, key(), new TransactionService.NewTransaction(EntryType.EXPENSE, a.id(),
                        new Money(a.currency(), amount), randomPastDate(random),
                        cats.get(random.nextInt(cats.size())), "Payee", null));
                modelBalance.merge(a.id(), -amount, Long::sum);
            } else if (op == 13) {
                // Reconcile to a nearby actual balance, sometimes exactly the ledger balance.
                Acct a = accts.get(random.nextInt(accts.size()));
                long current = modelBalance.getOrDefault(a.id(), 0L);
                long delta = random.nextInt(3) == 0 ? 0 : random.nextLong(-50_000, 50_000);
                reconciliations.reconcile(user, key(), a.id(), new Money(a.currency(), current + delta));
                modelBalance.put(a.id(), current + delta);
                modelInflows.merge(a.currency(), delta, Long::sum);
            } else if (op >= 10) {
                if (accts.size() < 2) {
                    continue;
                }
                Acct from = accts.get(random.nextInt(accts.size()));
                Acct to = accts.get(random.nextInt(accts.size()));
                if (from.id().equals(to.id())) {
                    continue;
                }
                boolean conversion = !from.currency().equals(to.currency());
                long sent = random.nextLong(1, 100_000);
                long received = conversion ? random.nextLong(1, 2_000_000) : sent;
                boolean withFee = random.nextBoolean();
                boolean feeOnSource = random.nextBoolean();
                Acct feeAcct = feeOnSource ? from : to;
                long feeAmount = random.nextLong(1, 2_000);
                UUID feeCat = cats.get(random.nextInt(cats.size()));
                boolean confirm = random.nextBoolean();
                long available = modelInflows.getOrDefault(from.currency(), 0L)
                        - modelAssignedTotal.getOrDefault(from.currency(), 0L);
                var request = new TransferService.NewTransfer(from.id(), new Money(from.currency(), sent),
                        to.id(), new Money(to.currency(), received),
                        withFee ? new TransferService.NewFee(feeOnSource ? FeeSide.SOURCE : FeeSide.DESTINATION,
                                new Money(feeAcct.currency(), feeAmount), feeCat) : null,
                        randomPastDate(random), null, confirm);
                if (conversion && available - sent < 0 && !confirm) {
                    assertThatThrownBy(() -> transfers.create(user, key(), request))
                            .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo("OVER_ASSIGN"));
                } else {
                    transfers.create(user, key(), request);
                    modelBalance.merge(from.id(), -sent, Long::sum);
                    modelBalance.merge(to.id(), received, Long::sum);
                    if (withFee) {
                        modelBalance.merge(feeAcct.id(), -feeAmount, Long::sum);
                    }
                    if (conversion) {
                        modelInflows.merge(from.currency(), -sent, Long::sum);
                        modelInflows.merge(to.currency(), received, Long::sum);
                    }
                }
            } else {
                String currency = accts.get(random.nextInt(accts.size())).currency();
                UUID cat = cats.get(random.nextInt(cats.size()));
                LocalDate period = List.of(DEC, JAN, FEB).get(random.nextInt(3));
                long target = random.nextLong(0, 400_000);
                boolean confirm = random.nextBoolean();
                String k = cat + "|" + period + "|" + currency;
                long current = modelAssigned.getOrDefault(k, 0L);
                long delta = target - current;
                long available = modelInflows.getOrDefault(currency, 0L) - modelAssignedTotal.getOrDefault(currency, 0L);
                boolean shouldReject = delta > 0 && available - delta < 0 && !confirm;
                if (shouldReject) {
                    assertThatThrownBy(() -> budget.assign(user, period, cat, new Money(currency, target), false))
                            .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo("OVER_ASSIGN"));
                } else {
                    budget.assign(user, period, cat, new Money(currency, target), confirm);
                    modelAssigned.put(k, target);
                    modelAssignedTotal.merge(currency, delta, Long::sum);
                }
            }
            checkInvariants(user, accts, modelBalance, modelInflows, modelAssignedTotal);
        }
    }

    private void checkInvariants(CurrentUser user, List<Acct> accts, Map<UUID, Long> modelBalance,
                                 Map<String, Long> modelInflows, Map<String, Long> modelAssignedTotal) {
        // Every account balance equals its opening balance plus posted entries (FR-002).
        for (Acct a : accts) {
            assertThat(accounts.get(user, a.id()).balance().minor()).isEqualTo(modelBalance.get(a.id()));
        }
        // Every transaction balances to zero per currency.
        Long unbalanced = jdbc.sql("""
                        select count(*) from (
                            select txn_id from journal_line where user_id = :userId
                            group by txn_id, currency having sum(amount_minor) <> 0) x
                        """)
                .param("userId", user.id()).query(Long.class).single();
        assertThat(unbalanced).isZero();

        for (String currency : CURRENCIES) {
            var view = budget.view(user, DEC, currency);
            long expectedAvailable = modelInflows.getOrDefault(currency, 0L) - modelAssignedTotal.getOrDefault(currency, 0L);
            assertThat(view.availableToAssign().minor()).isEqualTo(expectedAvailable);

            // Zero-based identity: every unit of cash is either in a category (now or in a
            // future period) or still available to assign.
            long futureAssigned = jdbc.sql("""
                            select coalesce(sum(delta_minor), 0) from budget_assignment
                            where user_id = :userId and currency = :currency and period_start > :p
                            """)
                    .param("userId", user.id()).param("currency", currency).param("p", DEC)
                    .query(Long.class).single();
            long categoryTotal = view.totalAvailable().minor();
            assertThat(categoryTotal + futureAssigned + view.availableToAssign().minor())
                    .isEqualTo(ledger.assetBalance(user.id(), currency));
        }
    }

    private static LocalDate randomPastDate(Random random) {
        return LocalDate.of(2026, 12, 1 + random.nextInt(16));
    }

    private CurrentUser newUser() {
        UUID id = UUID.randomUUID();
        jdbc.sql("insert into app_user (id, subject, time_zone) values (:id, :subject, 'Africa/Cairo')")
                .param("id", id).param("subject", "invariants|" + id).update();
        return new CurrentUser(id, ZoneId.of("Africa/Cairo"));
    }

    private static String key() {
        return "key-" + UUID.randomUUID();
    }
}
