package com.pos.backend.returns;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class ReturnCreditCalculatorTest {

    private static BigDecimal bd(String v) {
        return new BigDecimal(v);
    }

    @Test
    void returningTheWholeSingleUnitLine_creditsTheFullAmount() {
        BigDecimal credit = ReturnCreditCalculator.credit(bd("500.00"), 1, 1, 1, () -> bd("0.00"));

        assertThat(credit).isEqualByComparingTo("500.00");
    }

    @Test
    void returningEverythingAtOnce_creditsTheWholeLine() {
        BigDecimal credit = ReturnCreditCalculator.credit(bd("100.00"), 3, 3, 3, () -> bd("0.00"));

        assertThat(credit).isEqualByComparingTo("100.00");
    }

    @Test
    void partialReturn_isProportional() {
        // 1 of 3 units of a Rs. 100.00 line
        BigDecimal credit = ReturnCreditCalculator.credit(bd("100.00"), 3, 1, 3, () -> bd("0.00"));

        assertThat(credit).isEqualByComparingTo("33.33");
    }

    @Test
    void partialReturn_roundsHalfUp() {
        // 2 of 3 units of Rs. 10.00 = 6.666... -> 6.67
        BigDecimal credit = ReturnCreditCalculator.credit(bd("10.00"), 3, 2, 3, () -> bd("0.00"));

        assertThat(credit).isEqualByComparingTo("6.67");
    }

    @Test
    void discountedLine_creditsWhatWasActuallyPaid() {
        // 2 units, Rs. 100.00 before discount, customer paid 90.00 -> one unit is worth 45.00
        BigDecimal credit = ReturnCreditCalculator.credit(bd("90.00"), 2, 1, 2, () -> bd("0.00"));

        assertThat(credit).isEqualByComparingTo("45.00");
    }

    @Test
    void returnedOneByOne_creditsAddUpToExactlyTheLineTotal() {
        BigDecimal lineTotal = bd("100.00");

        // 1st return: 1 unit, 3 still returnable
        BigDecimal first = ReturnCreditCalculator.credit(lineTotal, 3, 1, 3, () -> bd("0.00"));
        // 2nd return: 1 unit, 2 still returnable
        BigDecimal second = ReturnCreditCalculator.credit(lineTotal, 3, 1, 2, () -> first);
        // 3rd return: the LAST unit takes exactly the remainder
        BigDecimal third = ReturnCreditCalculator.credit(lineTotal, 3, 1, 1, () -> first.add(second));

        assertThat(first).isEqualByComparingTo("33.33");
        assertThat(second).isEqualByComparingTo("33.33");
        assertThat(third).isEqualByComparingTo("33.34");
        assertThat(first.add(second).add(third)).isEqualByComparingTo("100.00");
    }

    @Test
    void creditedSoFarIsOnlyLookedUpForTheLastUnits() {
        AtomicInteger lookups = new AtomicInteger();

        ReturnCreditCalculator.credit(bd("100.00"), 3, 1, 3, () -> {
            lookups.incrementAndGet();
            return bd("0.00");
        });
        assertThat(lookups.get()).isZero();

        ReturnCreditCalculator.credit(bd("100.00"), 3, 1, 1, () -> {
            lookups.incrementAndGet();
            return bd("66.66");
        });
        assertThat(lookups.get()).isEqualTo(1);
    }

    @Test
    void neverGoesNegative() {
        // defensive: if more was credited than the line was worth, the remainder is 0, not negative
        BigDecimal credit = ReturnCreditCalculator.credit(bd("100.00"), 3, 1, 1, () -> bd("100.01"));

        assertThat(credit).isEqualByComparingTo("0.00");
    }
}