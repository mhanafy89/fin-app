package app.finapp.budgeting;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import app.finapp.category.CategoryService;
import app.finapp.common.ApiException;
import app.finapp.identity.CurrentUser;
import app.finapp.ledger.LedgerQueries;
import app.finapp.ledger.PoolGuard;
import app.finapp.money.CurrencyRegistry;
import app.finapp.money.Money;

/**
 * Zero-based monthly budget with one pool per currency (ADR 0003, PRD FR-004).
 *
 * <ul>
 *   <li>available to assign = inflows dated up to the period end − all assignments in the currency</li>
 *   <li>category available = assignments up to the period + activity up to the period end</li>
 * </ul>
 */
@Service
public class BudgetService implements PoolGuard {

    public record CategoryLine(UUID categoryId, String name, Money assigned, Money activity, Money available) {
    }

    public record PeriodView(LocalDate periodStart, LocalDate periodEnd, String currency, boolean editable,
                             Money availableToAssign, List<CategoryLine> categories,
                             Money totalAssigned, Money totalActivity, Money totalAvailable) {
    }

    private static final LocalDate BEGINNING = LocalDate.of(1970, 1, 1);
    private static final LocalDate END_OF_TIME = LocalDate.of(9999, 12, 31);

    private final JdbcClient jdbc;
    private final LedgerQueries ledger;
    private final CategoryService categories;
    private final CurrencyRegistry currencies;
    private final Clock clock;

    public BudgetService(JdbcClient jdbc, LedgerQueries ledger, CategoryService categories,
                         CurrencyRegistry currencies, Clock clock) {
        this.jdbc = jdbc;
        this.ledger = ledger;
        this.categories = categories;
        this.currencies = currencies;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PeriodView view(CurrentUser user, LocalDate periodStart, String currency) {
        requirePeriodStart(periodStart);
        currencies.requireExponent(currency);
        LocalDate periodEnd = periodEnd(periodStart);

        Map<UUID, Long> assignedThis = assignedByCategory(user.id(), currency, periodStart, periodStart);
        Map<UUID, Long> assignedToDate = assignedByCategory(user.id(), currency, BEGINNING, periodStart);
        Map<UUID, Long> spentThis = ledger.spendingByCategory(user.id(), currency, periodStart, periodEnd);
        Map<UUID, Long> spentToDate = ledger.spendingByCategory(user.id(), currency, BEGINNING, periodEnd);
        long availableToAssign = ledger.inflowsToAssign(user.id(), currency, periodEnd) - totalAssigned(user.id(), currency);

        List<CategoryLine> lines = categories.list(user).stream()
                .map(c -> new CategoryLine(c.id(), c.name(),
                        new Money(currency, assignedThis.getOrDefault(c.id(), 0L)),
                        new Money(currency, -spentThis.getOrDefault(c.id(), 0L)),
                        new Money(currency, assignedToDate.getOrDefault(c.id(), 0L) - spentToDate.getOrDefault(c.id(), 0L))))
                .toList();

        Money zero = Money.zero(currency);
        return new PeriodView(periodStart, periodEnd, currency,
                !periodStart.isBefore(currentPeriodStart(user)),
                new Money(currency, availableToAssign), lines,
                lines.stream().map(CategoryLine::assigned).reduce(zero, Money::plus),
                lines.stream().map(CategoryLine::activity).reduce(zero, Money::plus),
                lines.stream().map(CategoryLine::available).reduce(zero, Money::plus));
    }

    /**
     * Sets the amount assigned to a category for a period. Raising it beyond available to assign
     * fails with 409 OVER_ASSIGN unless {@code confirmOverAssign} is true (FR-004: never silently).
     */
    @Transactional
    public PeriodView assign(CurrentUser user, LocalDate periodStart, UUID categoryId, Money target,
                             boolean confirmOverAssign) {
        requirePeriodStart(periodStart);
        int exponent = currencies.requireExponent(target.currency());
        if (periodStart.isBefore(currentPeriodStart(user))) {
            throw ApiException.unprocessable("PERIOD_CLOSED",
                    "Past periods are read-only until rollover rules are available");
        }
        if (target.isNegative()) {
            throw ApiException.unprocessable("AMOUNT_NEGATIVE", "Assigned amount cannot be negative");
        }
        categories.get(user, categoryId);

        lockBudget(user);

        String currency = target.currency();
        long current = assignedByCategory(user.id(), currency, periodStart, periodStart).getOrDefault(categoryId, 0L);
        long delta = Math.subtractExact(target.minor(), current);
        if (delta == 0) {
            return view(user, periodStart, currency);
        }
        if (delta > 0) {
            requireAvailable(user, new Money(currency, delta), confirmOverAssign, exponent);
        }
        jdbc.sql("""
                        insert into budget_assignment (user_id, category_id, period_start, period_end, currency, delta_minor)
                        values (:userId, :categoryId, :start, :end, :currency, :delta)
                        """)
                .param("userId", user.id()).param("categoryId", categoryId)
                .param("start", periodStart).param("end", periodEnd(periodStart))
                .param("currency", currency).param("delta", delta)
                .update();
        return view(user, periodStart, currency);
    }

    /** Conversions out of a pool use the same guard as assignments (ADR 0007). */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void checkOutflow(CurrentUser user, Money outflow, boolean confirmed) {
        lockBudget(user);
        requireAvailable(user, outflow, confirmed, currencies.requireExponent(outflow.currency()));
    }

    /** Serializes budget-affecting writes per user so two concurrent ones cannot both pass the check. */
    private void lockBudget(CurrentUser user) {
        jdbc.sql("select id from app_user where id = :id for update").param("id", user.id()).query(UUID.class).single();
    }

    private void requireAvailable(CurrentUser user, Money outflow, boolean confirmed, int exponent) {
        String currency = outflow.currency();
        // No future-dated inflows exist (ADR 0002), so this is the live pool for every editable period.
        long available = ledger.inflowsToAssign(user.id(), currency, END_OF_TIME) - totalAssigned(user.id(), currency);
        if (available - outflow.minor() < 0 && !confirmed) {
            throw new ApiException(HttpStatus.CONFLICT, "OVER_ASSIGN",
                    "This exceeds available to assign",
                    Map.of("availableToAssign", new Money(currency, available).format(exponent),
                            "currency", currency));
        }
    }

    LocalDate currentPeriodStart(CurrentUser user) {
        return user.today(clock).withDayOfMonth(1);
    }

    private static LocalDate periodEnd(LocalDate periodStart) {
        return periodStart.plusMonths(1).minusDays(1);
    }

    private static void requirePeriodStart(LocalDate periodStart) {
        if (periodStart.getDayOfMonth() != 1) {
            throw ApiException.unprocessable("INVALID_PERIOD", "Budget periods start on the first day of a month");
        }
    }

    private Map<UUID, Long> assignedByCategory(UUID userId, String currency, LocalDate fromStart, LocalDate toStart) {
        return jdbc.sql("""
                        select category_id, sum(delta_minor) as assigned
                        from budget_assignment
                        where user_id = :userId and currency = :currency
                          and period_start between :from and :to
                        group by category_id
                        """)
                .param("userId", userId).param("currency", currency).param("from", fromStart).param("to", toStart)
                .query((rs, n) -> Map.entry(rs.getObject("category_id", UUID.class), rs.getLong("assigned")))
                .list().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    private long totalAssigned(UUID userId, String currency) {
        return jdbc.sql("select coalesce(sum(delta_minor), 0) from budget_assignment where user_id = :userId and currency = :currency")
                .param("userId", userId).param("currency", currency)
                .query(Long.class).single();
    }
}
