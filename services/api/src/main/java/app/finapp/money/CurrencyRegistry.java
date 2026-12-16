package app.finapp.money;

import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import app.finapp.common.ApiException;

/** Enabled currencies and their minor-unit exponents, loaded from the {@code currency} table. */
@Component
public class CurrencyRegistry {

    private final JdbcClient jdbc;
    private volatile Map<String, Integer> exponents;

    public CurrencyRegistry(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Integer> exponentOf(String code) {
        return Optional.ofNullable(load().get(code));
    }

    /** Returns the exponent, or fails with 422 UNSUPPORTED_CURRENCY. */
    public int requireExponent(String code) {
        return exponentOf(code).orElseThrow(() -> ApiException.unprocessable(
                "UNSUPPORTED_CURRENCY", "Currency " + code + " is not supported"));
    }

    private Map<String, Integer> load() {
        Map<String, Integer> current = exponents;
        if (current == null) {
            current = jdbc.sql("select code, exponent from currency where enabled")
                    .query((rs, n) -> Map.entry(rs.getString("code"), rs.getInt("exponent")))
                    .list().stream()
                    .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
            exponents = current;
        }
        return current;
    }
}
