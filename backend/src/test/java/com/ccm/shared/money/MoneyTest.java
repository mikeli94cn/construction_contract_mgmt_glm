package com.ccm.shared.money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ccm.shared.error.BusinessException;
import com.ccm.shared.error.ErrorCodes;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class MoneyTest {

    @Test
    void amountsAreNormalizedToTwoDecimals() {
        Money money = new Money(new BigDecimal("12.5"), "CNY");

        assertThat(money.amount()).isEqualByComparingTo("12.50");
        assertThat(money.amount().scale()).isEqualTo(2);
    }

    @Test
    void addsAndSubtractsWithinTheSameCurrency() {
        Money a = Money.of("100.10", "USD");
        Money b = Money.of("0.90", "USD");

        assertThat(a.add(b).amount()).isEqualByComparingTo("101.00");
        assertThat(a.subtract(b).amount()).isEqualByComparingTo("99.20");
        assertThat(a.add(b).currencyCode()).isEqualTo("USD");
    }

    @Test
    void refusesToMixCurrencies() {
        Money cny = Money.of("100.00", "CNY");
        Money usd = Money.of("1.00", "USD");

        assertThatThrownBy(() -> cny.add(usd))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(ErrorCodes.VALIDATION_FAILED));
        assertThatThrownBy(() -> cny.subtract(usd)).isInstanceOf(BusinessException.class);
    }

    @Test
    void rejectsInvalidCurrencyCodes() {
        for (String invalid : new String[] {null, "", "EU", "EURO", "cny", "12A"}) {
            assertThatThrownBy(() -> new Money(BigDecimal.ONE, invalid))
                    .as("currency '%s'", invalid)
                    .isInstanceOf(BusinessException.class);
        }
    }

    @Test
    void rejectsNullAmount() {
        assertThatThrownBy(() -> new Money(null, "CNY")).isInstanceOf(BusinessException.class);
    }

    @Test
    void parseNormalizesUserInput() {
        Money money = Money.parse(new BigDecimal("7"), " cny ");

        assertThat(money.currencyCode()).isEqualTo("CNY");
        assertThat(money.amount()).isEqualByComparingTo("7.00");
    }

    @Test
    void detectsNegativeAmounts() {
        assertThat(Money.of("-0.01", "CNY").isNegative()).isTrue();
        assertThat(Money.of("0.00", "CNY").isNegative()).isFalse();
    }
}
