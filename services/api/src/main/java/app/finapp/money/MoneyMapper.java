package app.finapp.money;

import org.springframework.stereotype.Component;

/** Converts between {@link MoneyDto} (API) and {@link Money} (domain). */
@Component
public class MoneyMapper {

    private final CurrencyRegistry currencies;

    public MoneyMapper(CurrencyRegistry currencies) {
        this.currencies = currencies;
    }

    public Money toMoney(MoneyDto dto) {
        return Money.parse(dto.amount(), dto.currency(), currencies.requireExponent(dto.currency()));
    }

    /** Parses and requires a strictly positive amount. */
    public Money toPositiveMoney(MoneyDto dto) {
        Money money = toMoney(dto);
        if (money.minor() <= 0) {
            throw new InvalidMoneyException("AMOUNT_NOT_POSITIVE", "Amount must be greater than zero");
        }
        return money;
    }

    public MoneyDto toDto(Money money) {
        return new MoneyDto(money.format(currencies.requireExponent(money.currency())), money.currency());
    }
}
