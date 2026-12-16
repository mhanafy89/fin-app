package app.finapp.money;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * An amount in integer minor units of one ISO 4217 currency. No floating point is used.
 */
public record Money(String currency, long minor) {

    /** Largest accepted magnitude per amount: 999,999,999,999.99 for a 2-decimal currency. */
    public static final long MAX_ABS_MINOR = 99_999_999_999_999L;

    public Money {
        Objects.requireNonNull(currency, "currency");
    }

    public static Money zero(String currency) {
        return new Money(currency, 0);
    }

    public Money plus(Money other) {
        requireSameCurrency(other);
        return new Money(currency, Math.addExact(minor, other.minor));
    }

    public Money minus(Money other) {
        requireSameCurrency(other);
        return new Money(currency, Math.subtractExact(minor, other.minor));
    }

    public Money negate() {
        return new Money(currency, Math.negateExact(minor));
    }

    public boolean isNegative() {
        return minor < 0;
    }

    /**
     * Parses a decimal string such as {@code "350.50"}. Rejects more fraction digits than the
     * currency allows instead of rounding.
     */
    public static Money parse(String amount, String currency, int exponent) {
        if (amount == null || !amount.matches("-?\\d{1,15}(\\.\\d{1,4})?")) {
            throw new InvalidMoneyException("INVALID_AMOUNT", "Amount must be a plain decimal number");
        }
        BigDecimal value = new BigDecimal(amount);
        if (value.stripTrailingZeros().scale() > exponent) {
            throw new InvalidMoneyException("UNSUPPORTED_PRECISION",
                    currency + " amounts allow at most " + exponent + " decimal places");
        }
        long minor = value.movePointRight(exponent).longValueExact();
        if (Math.abs(minor) > MAX_ABS_MINOR) {
            throw new InvalidMoneyException("AMOUNT_TOO_LARGE", "Amount exceeds the supported maximum");
        }
        return new Money(currency, minor);
    }

    /** Formats with exactly {@code exponent} fraction digits, e.g. {@code "-350.50"}. */
    public String format(int exponent) {
        return BigDecimal.valueOf(minor, exponent).toPlainString();
    }

    private void requireSameCurrency(Money other) {
        if (!currency.equals(other.currency)) {
            throw new IllegalArgumentException("Currency mismatch: " + currency + " vs " + other.currency);
        }
    }
}
