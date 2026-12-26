package com.pos.backend.sale;

import com.pos.backend.common.exception.BusinessRuleException;
import com.pos.backend.payment.Payment;
import com.pos.backend.payment.PaymentMethod;
import com.pos.backend.sale.dto.CreateSaleRequest;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

// Pure logic (no database, no Spring): works out which payment rows to save and how much change to give.
// CARD/OTHER: the amount is exactly what was charged.
// CASH: the amount is what the customer handed over; we keep (amountDue - non-cash) and give the rest back.
final class PaymentPlanner {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    record Plan(List<Payment> payments, BigDecimal change) {}

    private PaymentPlanner() {}

    static Plan plan(BigDecimal amountDue, List<CreateSaleRequest.Payment> requested) {
        Set<PaymentMethod> seen = EnumSet.noneOf(PaymentMethod.class);
        List<Payment> payments = new ArrayList<>();
        BigDecimal nonCash = ZERO;
        BigDecimal cashHanded = null;

        for (CreateSaleRequest.Payment p : requested) {
            if (!seen.add(p.method())) {
                throw new BusinessRuleException("Payment method used twice: " + p.method());
            }
            if (p.method() == PaymentMethod.CASH) {
                cashHanded = p.amount();
            } else {
                nonCash = nonCash.add(p.amount());
                payments.add(newPayment(p.method(), p.amount(), p.referenceNo()));
            }
        }
        if (nonCash.compareTo(amountDue) > 0) {
            throw new BusinessRuleException("Card/other payments are more than the amount due");
        }

        BigDecimal cashDue = amountDue.subtract(nonCash);
        BigDecimal change = ZERO;
        if (cashDue.signum() == 0) {
            if (cashHanded != null) {
                throw new BusinessRuleException("Cash is not needed: other payments already cover the amount due");
            }
        } else {
            if (cashHanded == null || cashHanded.compareTo(cashDue) < 0) {
                throw new BusinessRuleException("Payments are less than the amount due");
            }
            change = cashHanded.subtract(cashDue);
            payments.add(0, newPayment(PaymentMethod.CASH, cashDue, null));   // net cash kept
        }
        return new Plan(payments, change);
    }

    private static Payment newPayment(PaymentMethod method, BigDecimal amount, String referenceNo) {
        String ref = (referenceNo == null || referenceNo.isBlank()) ? null : referenceNo.trim();
        return Payment.builder().method(method).amount(amount).status("COMPLETED").referenceNo(ref).build();
    }
}