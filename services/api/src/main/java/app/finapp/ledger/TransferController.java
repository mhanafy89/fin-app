package app.finapp.ledger;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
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
import app.finapp.ledger.TransferService.FeeSide;
import app.finapp.ledger.TransferService.Kind;
import app.finapp.ledger.TransferService.Transfer;
import app.finapp.money.MoneyDto;
import app.finapp.money.MoneyMapper;

@RestController
@RequestMapping("/api/transfers")
public class TransferController {

    public record FeeRequest(@NotNull FeeSide chargedTo, @NotNull @Valid MoneyDto amount, @NotNull UUID categoryId) {
    }

    public record CreateTransferRequest(
            @NotNull UUID sourceAccountId,
            @NotNull @Valid MoneyDto sourceAmount,
            @NotNull UUID destinationAccountId,
            @NotNull @Valid MoneyDto destinationAmount,
            @Valid @Nullable FeeRequest fee,
            @NotNull LocalDate effectiveDate,
            @Nullable @Size(max = 1000) String memo,
            @Nullable Boolean confirmOverAssign) {
    }

    public record FeeResponse(UUID transactionId, UUID accountId, MoneyDto amount, UUID categoryId) {
    }

    public record TransferResponse(UUID id, Kind kind, LocalDate effectiveDate, UUID sourceAccountId,
                                   MoneyDto sourceAmount, UUID destinationAccountId, MoneyDto destinationAmount,
                                   String rate, String rateSource, @Nullable FeeResponse fee,
                                   @Nullable String memo, OffsetDateTime createdAt) {
    }

    private final TransferService transfers;
    private final CurrentUserProvider currentUser;
    private final MoneyMapper money;

    public TransferController(TransferService transfers, CurrentUserProvider currentUser, MoneyMapper money) {
        this.transfers = transfers;
        this.currentUser = currentUser;
        this.money = money;
    }

    @PostMapping
    ResponseEntity<TransferResponse> create(@RequestHeader("Idempotency-Key") String key,
                                            @Valid @RequestBody CreateTransferRequest request) {
        var user = currentUser.get();
        var fee = request.fee() == null ? null : new TransferService.NewFee(
                request.fee().chargedTo(), money.toMoney(request.fee().amount()), request.fee().categoryId());
        var outcome = transfers.create(user, key, new TransferService.NewTransfer(
                request.sourceAccountId(), money.toMoney(request.sourceAmount()),
                request.destinationAccountId(), money.toMoney(request.destinationAmount()),
                fee, request.effectiveDate(), request.memo(), Boolean.TRUE.equals(request.confirmOverAssign())));
        var body = toResponse(transfers.get(user, outcome.resourceId()));
        return outcome.replayed()
                ? ResponseEntity.ok().header("Idempotent-Replayed", "true").body(body)
                : ResponseEntity.status(HttpStatus.CREATED).body(body);
    }

    @GetMapping("/{id}")
    TransferResponse get(@PathVariable UUID id) {
        return toResponse(transfers.get(currentUser.get(), id));
    }

    private TransferResponse toResponse(Transfer t) {
        var fee = t.fee() == null ? null : new FeeResponse(t.fee().transactionId(), t.fee().accountId(),
                money.toDto(t.fee().amount()), t.fee().categoryId());
        return new TransferResponse(t.id(), t.kind(), t.effectiveDate(), t.sourceAccountId(),
                money.toDto(t.sourceAmount()), t.destinationAccountId(), money.toDto(t.destinationAmount()),
                t.rate().toPlainString(), t.rateSource(), fee, t.memo(), t.createdAt());
    }
}
