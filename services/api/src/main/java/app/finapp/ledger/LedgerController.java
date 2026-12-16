package app.finapp.ledger;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import app.finapp.identity.CurrentUserProvider;
import app.finapp.ledger.AccountService.Account;
import app.finapp.ledger.AccountService.AccountType;
import app.finapp.ledger.TransactionService.EntryType;
import app.finapp.ledger.TransactionService.Transaction;
import app.finapp.money.CurrencyRegistry;
import app.finapp.money.MoneyDto;
import app.finapp.money.MoneyMapper;

@RestController
@RequestMapping("/api")
public class LedgerController {

    public record CreateAccountRequest(
            @NotBlank @Size(max = 100) String name,
            @NotNull AccountType type,
            @NotBlank @Pattern(regexp = "[A-Z]{3}") String currency,
            @Valid @Nullable MoneyDto openingBalance,
            @Nullable LocalDate openingDate) {
    }

    public record AccountResponse(UUID id, String name, AccountType type, String kind, String currency,
                                  MoneyDto balance, OffsetDateTime createdAt, OffsetDateTime lastReconciledAt,
                                  boolean stale) {
    }

    public record ReconcileRequest(@NotNull @Valid MoneyDto actualBalance) {
    }

    public record ReconciliationResponse(UUID id, UUID accountId, OffsetDateTime reconciledAt,
                                         LocalDate effectiveDate, MoneyDto ledgerBalance, MoneyDto actualBalance,
                                         MoneyDto adjustment, @Nullable UUID adjustmentTransactionId) {
    }

    public record CreateTransactionRequest(
            @NotNull EntryType type,
            @NotNull UUID accountId,
            @NotNull @Valid MoneyDto amount,
            @NotNull LocalDate effectiveDate,
            @Nullable UUID categoryId,
            @Nullable @Size(max = 200) String payee,
            @Nullable @Size(max = 1000) String memo) {
    }

    public record TransactionResponse(UUID id, String type, String status, LocalDate effectiveDate,
                                      UUID accountId, MoneyDto amount, @Nullable UUID categoryId,
                                      @Nullable String payee, @Nullable String memo, OffsetDateTime createdAt) {
    }

    private final AccountService accounts;
    private final ReconciliationService reconciliations;
    private final TransactionService transactions;
    private final CurrentUserProvider currentUser;
    private final MoneyMapper money;
    private final CurrencyRegistry currencies;

    public LedgerController(AccountService accounts, ReconciliationService reconciliations,
                            TransactionService transactions, CurrentUserProvider currentUser, MoneyMapper money,
                            CurrencyRegistry currencies) {
        this.accounts = accounts;
        this.reconciliations = reconciliations;
        this.transactions = transactions;
        this.currentUser = currentUser;
        this.money = money;
        this.currencies = currencies;
    }

    @PostMapping("/accounts")
    ResponseEntity<AccountResponse> createAccount(@RequestHeader("Idempotency-Key") String key,
                                                  @Valid @RequestBody CreateAccountRequest request) {
        currencies.requireExponent(request.currency());
        var user = currentUser.get();
        var opening = request.openingBalance() == null ? null : money.toMoney(request.openingBalance());
        var outcome = accounts.create(user, key, new AccountService.NewAccount(
                request.name(), request.type(), request.currency(), opening, request.openingDate()));
        return created(outcome.replayed(), toResponse(accounts.get(user, outcome.resourceId())));
    }

    @GetMapping("/accounts")
    List<AccountResponse> listAccounts() {
        return accounts.list(currentUser.get()).stream().map(this::toResponse).toList();
    }

    @GetMapping("/accounts/{id}")
    AccountResponse getAccount(@PathVariable UUID id) {
        return toResponse(accounts.get(currentUser.get(), id));
    }

    /** Reconciles the account to the actual balance; a difference posts a balance adjustment (ADR 0008). */
    @PostMapping("/accounts/{id}/reconciliations")
    ResponseEntity<ReconciliationResponse> reconcile(@RequestHeader("Idempotency-Key") String key,
                                                     @PathVariable UUID id,
                                                     @Valid @RequestBody ReconcileRequest request) {
        var user = currentUser.get();
        var outcome = reconciliations.reconcile(user, key, id, money.toMoney(request.actualBalance()));
        return created(outcome.replayed(), toResponse(reconciliations.get(user, outcome.resourceId())));
    }

    @GetMapping("/accounts/{id}/reconciliations")
    List<ReconciliationResponse> listReconciliations(@PathVariable UUID id) {
        return reconciliations.list(currentUser.get(), id).stream().map(this::toResponse).toList();
    }

    @PostMapping("/transactions")
    ResponseEntity<TransactionResponse> createTransaction(@RequestHeader("Idempotency-Key") String key,
                                                          @Valid @RequestBody CreateTransactionRequest request) {
        var user = currentUser.get();
        var outcome = transactions.create(user, key, new TransactionService.NewTransaction(
                request.type(), request.accountId(), money.toMoney(request.amount()), request.effectiveDate(),
                request.categoryId(), request.payee(), request.memo()));
        return created(outcome.replayed(), toResponse(transactions.get(user, outcome.resourceId())));
    }

    @GetMapping("/transactions/{id}")
    TransactionResponse getTransaction(@PathVariable UUID id) {
        return toResponse(transactions.get(currentUser.get(), id));
    }

    private static <T> ResponseEntity<T> created(boolean replayed, T body) {
        return replayed
                ? ResponseEntity.ok().header("Idempotent-Replayed", "true").body(body)
                : ResponseEntity.status(HttpStatus.CREATED).body(body);
    }

    private AccountResponse toResponse(Account a) {
        return new AccountResponse(a.id(), a.name(), a.type(), a.kind(), a.currency(),
                money.toDto(a.balance()), a.createdAt(), a.lastReconciledAt(), a.stale());
    }

    private ReconciliationResponse toResponse(ReconciliationService.Reconciliation r) {
        return new ReconciliationResponse(r.id(), r.accountId(), r.reconciledAt(), r.effectiveDate(),
                money.toDto(r.ledgerBalance()), money.toDto(r.actualBalance()), money.toDto(r.adjustment()),
                r.adjustmentTransactionId());
    }

    private TransactionResponse toResponse(Transaction t) {
        return new TransactionResponse(t.id(), t.type(), t.status(), t.effectiveDate(), t.accountId(),
                money.toDto(t.amount()), t.categoryId(), t.payee(), t.memo(), t.createdAt());
    }
}
