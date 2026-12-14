package com.ledgercore.common.money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class MoneyTest {

    @ParameterizedTest
    @CsvSource({
            "0, 0",
            "1, 100",
            "1.5, 150",
            "1.50, 150",
            "0.01, 1",
            "10000, 1000000",
            "1000000, 100000000",       // ₹10,00,000: the default per-transaction maximum (D15)
            "' 25.75 ', 2575"           // surrounding whitespace is ignored
    })
    void parsesRupeesIntoExactPaise(String rupees, long expectedPaise) {
        assertThat(Money.parseRupees(rupees)).isEqualTo(expectedPaise);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "-1", "+1", "1.234", "1,000", "1e3", "abc", ".5", "1.", "₹10"})
    void rejectsInvalidRupeeStrings(String rupees) {
        assertThatThrownBy(() -> Money.parseRupees(rupees)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsRupeeAmountsThatDoNotFitInALong() {
        assertThatThrownBy(() -> Money.parseRupees("99999999999999999"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("out of range");
    }

    @ParameterizedTest
    @CsvSource({
            "0, ₹0.00",
            "5, ₹0.05",
            "100, ₹1.00",
            "99999, ₹999.99",
            "100000, '₹1,000.00'",
            "12345678, '₹1,23,456.78'",
            "100000000, '₹10,00,000.00'",
            "-500, -₹5.00",
            "-12345678, '-₹1,23,456.78'"
    })
    void formatsPaiseWithIndianGrouping(long paise, String expected) {
        assertThat(Money.format(paise)).isEqualTo(expected);
    }

    @Test
    void formatsExtremeValuesWithoutOverflow() {
        // Long.MAX_VALUE = 9223372036854775807 paise = 92233720368547758 rupees + 07 paise.
        assertThat(Money.format(Long.MAX_VALUE)).isEqualTo("₹92,23,37,20,36,85,47,758.07");
        assertThat(Money.format(Long.MIN_VALUE)).isEqualTo("-₹92,23,37,20,36,85,47,758.08");
    }

    @Test
    void parseAndFormatRoundTrip() {
        assertThat(Money.format(Money.parseRupees("123456.7"))).isEqualTo("₹1,23,456.70");
    }

    @Test
    void arithmeticIsExact() {
        // The classic floating-point failure: 0.1 + 0.2 != 0.3 as doubles.
        assertThat(0.1 + 0.2).isNotEqualTo(0.3);
        assertThat(Money.add(10, 20)).isEqualTo(30);
        assertThat(Money.subtract(30, 20)).isEqualTo(10);
        assertThat(Money.sum(10, 20, 30, -60)).isZero();
        assertThat(Money.sum()).isZero();
    }

    @Test
    void arithmeticFailsLoudlyOnOverflowInsteadOfWrappingAround() {
        assertThatThrownBy(() -> Money.add(Long.MAX_VALUE, 1)).isInstanceOf(ArithmeticException.class);
        assertThatThrownBy(() -> Money.subtract(Long.MIN_VALUE, 1)).isInstanceOf(ArithmeticException.class);
        assertThatThrownBy(() -> Money.sum(Long.MAX_VALUE, 1)).isInstanceOf(ArithmeticException.class);
    }
}
