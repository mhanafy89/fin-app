package app.finapp.money;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** API representation of money: a decimal string plus ISO 4217 code. */
public record MoneyDto(
        @NotBlank String amount,
        @NotBlank @Pattern(regexp = "[A-Z]{3}") String currency) {
}
