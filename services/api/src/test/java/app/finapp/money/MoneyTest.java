package app.finapp.money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class MoneyTest {

    @ParameterizedTest
    @CsvSource({
            "350.50, 35050",
            "350.5, 35050",
            "1000, 100000",
            "0.01, 1",
            "0, 0",
            "-12.30, -1230",
            "999999999999.99, 99999999999999",
    })
    void parsesDecimalStringsIntoMinorUnits(String amount, long expectedMinor) {
        assertThat(Money.parse(amount, "EGP", 2).minor()).isEqualTo(expectedMinor);
    }

    @Test
    void rejectsMorePrecisionThanTheCurrencyAllows() {
        assertThatThrownBy(() -> Money.parse("10.555", "EGP", 2))
                .isInstanceOfSatisfying(InvalidMoneyException.class,
                        e -> assertThat(e.code()).isEqualTo("UNSUPPORTED_PRECISION"));
    }

    @Test
    void acceptsTrailingZerosBeyondTheExponent() {
        assertThat(Money.parse("10.500", "SAR", 2).minor()).isEqualTo(1050);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "abc", "1,000.00", "1e3", "١٠٠", " 10", "10.", ".5", "+5", "1.00000"})
    void rejectsAnythingButPlainDecimals(String amount) {
        assertThatThrownBy(() -> Money.parse(amount, "EGP", 2))
                .isInstanceOfSatisfying(InvalidMoneyException.class,
                        e -> assertThat(e.code()).isEqualTo("INVALID_AMOUNT"));
    }

    @Test
    void rejectsAmountsAboveTheMaximum() {
        assertThatThrownBy(() -> Money.parse("1000000000000.00", "EGP", 2))
                .isInstanceOfSatisfying(InvalidMoneyException.class,
                        e -> assertThat(e.code()).isEqualTo("AMOUNT_TOO_LARGE"));
    }

    @Test
    void formatsWithExactlyTheCurrencyExponent() {
        assertThat(new Money("EGP", 35050).format(2)).isEqualTo("350.50");
        assertThat(new Money("EGP", -5).format(2)).isEqualTo("-0.05");
        assertThat(new Money("EGP", 0).format(2)).isEqualTo("0.00");
    }

    @Test
    void parseAndFormatRoundTripForRandomAmounts() {
        Random random = new Random(20261216L);
        for (int i = 0; i < 10_000; i++) {
            long minor = random.nextLong(-Money.MAX_ABS_MINOR, Money.MAX_ABS_MINOR + 1);
            Money money = new Money("SAR", minor);
            assertThat(Money.parse(money.format(2), "SAR", 2)).isEqualTo(money);
        }
    }

    @Test
    void arithmeticRefusesToMixCurrencies() {
        assertThatThrownBy(() -> new Money("EGP", 1).plus(new Money("SAR", 1)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
