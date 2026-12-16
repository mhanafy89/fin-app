package app.finapp.budgeting;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import app.finapp.budgeting.BudgetService.PeriodView;
import app.finapp.identity.CurrentUserProvider;
import app.finapp.money.MoneyDto;
import app.finapp.money.MoneyMapper;

@RestController
@RequestMapping("/api/budget/periods")
public class BudgetController {

    public record AssignRequest(@NotNull @Valid MoneyDto amount, @Nullable Boolean confirmOverAssign) {
    }

    public record CategoryLineResponse(UUID categoryId, String name, MoneyDto assigned, MoneyDto activity,
                                       MoneyDto available) {
    }

    public record PeriodResponse(LocalDate periodStart, LocalDate periodEnd, String currency, boolean editable,
                                 MoneyDto availableToAssign, List<CategoryLineResponse> categories,
                                 MoneyDto totalAssigned, MoneyDto totalActivity, MoneyDto totalAvailable) {
    }

    private final BudgetService budget;
    private final CurrentUserProvider currentUser;
    private final MoneyMapper money;

    public BudgetController(BudgetService budget, CurrentUserProvider currentUser, MoneyMapper money) {
        this.budget = budget;
        this.currentUser = currentUser;
        this.money = money;
    }

    @GetMapping("/{periodStart}")
    PeriodResponse view(@PathVariable LocalDate periodStart, @RequestParam String currency) {
        return toResponse(budget.view(currentUser.get(), periodStart, currency));
    }

    /** Sets (not adds to) the assigned amount, so retries are naturally idempotent. */
    @PutMapping("/{periodStart}/categories/{categoryId}/assigned")
    PeriodResponse assign(@PathVariable LocalDate periodStart, @PathVariable UUID categoryId,
                          @Valid @RequestBody AssignRequest request) {
        return toResponse(budget.assign(currentUser.get(), periodStart, categoryId,
                money.toMoney(request.amount()), Boolean.TRUE.equals(request.confirmOverAssign())));
    }

    private PeriodResponse toResponse(PeriodView v) {
        return new PeriodResponse(v.periodStart(), v.periodEnd(), v.currency(), v.editable(),
                money.toDto(v.availableToAssign()),
                v.categories().stream().map(c -> new CategoryLineResponse(c.categoryId(), c.name(),
                        money.toDto(c.assigned()), money.toDto(c.activity()), money.toDto(c.available()))).toList(),
                money.toDto(v.totalAssigned()), money.toDto(v.totalActivity()), money.toDto(v.totalAvailable()));
    }
}
