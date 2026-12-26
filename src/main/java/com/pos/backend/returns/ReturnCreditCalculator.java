package com.pos.backend.returns;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.function.Supplier;

// Pure logic: how much credit a returned quantity of one sale line is worth.
// Credit = what the customer actually PAID for those units (discount already inside lineTotal).
final class ReturnCreditCalculator {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    private ReturnCreditCalculator() {}

    // creditedSoFar is only asked for when the LAST units of the line are returned,
    // so the line's credits always add up to exactly lineTotal (cents never go missing).
    static BigDecimal credit(BigDecimal lineTotal, int soldQuantity, int returningQuantity,
                             int remainingQuantity, Supplier<BigDecimal> creditedSoFar) {
        if (returningQuantity == remainingQuantity) {
            return lineTotal.subtract(creditedSoFar.get()).max(ZERO);
        }
        return lineTotal
                .multiply(BigDecimal.valueOf(returningQuantity))
                .divide(BigDecimal.valueOf(soldQuantity), 2, RoundingMode.HALF_UP);
    }
}