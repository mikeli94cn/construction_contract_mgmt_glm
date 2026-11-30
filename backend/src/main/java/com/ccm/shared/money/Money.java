package com.ccm.shared.money;

import com.ccm.shared.error.BusinessException;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Monetary amount paired with an ISO 4217 currency code (decision A1).
 * Amounts use {@link BigDecimal} (engineering requirement); arithmetic refuses
 * to mix currencies. Money is created once and never mutated.
 *
 * <p>Persisted as an embeddable with two columns (amount + currency); each owning
 * entity renames the columns with {@code @AttributeOverrides}.</p>
 */
@Embeddable
public record Money(
        @Column(name = "amount", precision = 18, scale = 2) BigDecimal amount,
        @Column(name = "currency_code", length = 3) String currencyCode) {

    private static final Pattern ISO_4217 = Pattern.compile("^[A-Z]{3}$");
    private static final int SCALE = 2;

    public Money {
        if (amount == null) {
            throw BusinessException.validation("Money amount must not be null");
        }
        if (currencyCode == null || !ISO_4217.matcher(currencyCode).matches()) {
            throw BusinessException.validation("Currency code must be a 3-letter ISO 4217 code");
        }
        amount = amount.setScale(SCALE, RoundingMode.HALF_UP);
    }

    public static Money of(String amount, String currencyCode) {
        return new Money(new BigDecimal(amount), currencyCode);
    }

    public Money add(Money other) {
        requireSameCurrency(other);
        return new Money(amount.add(other.amount), currencyCode);
    }

    public Money subtract(Money other) {
        requireSameCurrency(other);
        return new Money(amount.subtract(other.amount), currencyCode);
    }

    public boolean isNegative() {
        return amount.signum() < 0;
    }

    private void requireSameCurrency(Money other) {
        if (!currencyCode.equals(other.currencyCode)) {
            throw BusinessException.validation("Cannot operate on amounts in different currencies (%s vs %s)"
                    .formatted(currencyCode, other.currencyCode));
        }
    }

    /** Builds a value from user input: trims and upper-cases the currency code. */
    public static Money parse(BigDecimal amount, String currencyCode) {
        Objects.requireNonNull(amount, "amount");
        return new Money(amount, currencyCode == null ? "" : currencyCode.trim().toUpperCase());
    }
}
