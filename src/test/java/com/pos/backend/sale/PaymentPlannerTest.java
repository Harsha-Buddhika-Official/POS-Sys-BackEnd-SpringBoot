package com.pos.backend.sale;

import com.pos.backend.common.exception.BusinessRuleException;
import com.pos.backend.payment.PaymentMethod;
import com.pos.backend.sale.dto.CreateSaleRequest;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentPlannerTest {

    private static BigDecimal bd(String v) {
        return new BigDecimal(v);
    }

    private static CreateSaleRequest.Payment cash(String amount) {
        return new CreateSaleRequest.Payment(PaymentMethod.CASH, bd(amount), null);
    }

    private static CreateSaleRequest.Payment card(String amount, String ref) {
        return new CreateSaleRequest.Payment(PaymentMethod.CARD, bd(amount), ref);
    }

    @Test
    void exactCash_noChange() {
        var plan = PaymentPlanner.plan(bd("1000.00"), List.of(cash("1000.00")));

        assertThat(plan.payments()).hasSize(1);
        assertThat(plan.payments().get(0).getMethod()).isEqualTo(PaymentMethod.CASH);
        assertThat(plan.payments().get(0).getAmount()).isEqualByComparingTo("1000.00");
        assertThat(plan.change()).isEqualByComparingTo("0.00");
    }

    @Test
    void cashOverpaid_savesNetAmountAndReturnsChange() {
        var plan = PaymentPlanner.plan(bd("1000.00"), List.of(cash("1500.00")));

        // what is SAVED is the amount kept (1000), not what was handed over (1500)
        assertThat(plan.payments().get(0).getAmount()).isEqualByComparingTo("1000.00");
        assertThat(plan.change()).isEqualByComparingTo("500.00");
    }

    @Test
    void splitCardAndCash_cashCoversTheRest() {
        var plan = PaymentPlanner.plan(bd("1000.00"), List.of(card("400.00", "  SLIP-1  "), cash("1000.00")));

        assertThat(plan.payments()).hasSize(2);
        // cash row is placed first
        assertThat(plan.payments().get(0).getMethod()).isEqualTo(PaymentMethod.CASH);
        assertThat(plan.payments().get(0).getAmount()).isEqualByComparingTo("600.00");
        assertThat(plan.payments().get(1).getMethod()).isEqualTo(PaymentMethod.CARD);
        assertThat(plan.payments().get(1).getAmount()).isEqualByComparingTo("400.00");
        assertThat(plan.payments().get(1).getReferenceNo()).isEqualTo("SLIP-1");   // trimmed
        assertThat(plan.change()).isEqualByComparingTo("400.00");                  // 1000 handed - 600 due
    }

    @Test
    void cardOnly_noCashRow() {
        var plan = PaymentPlanner.plan(bd("1000.00"), List.of(card("1000.00", null)));

        assertThat(plan.payments()).hasSize(1);
        assertThat(plan.payments().get(0).getMethod()).isEqualTo(PaymentMethod.CARD);
        assertThat(plan.change()).isEqualByComparingTo("0.00");
    }

    @Test
    void blankReference_becomesNull() {
        var plan = PaymentPlanner.plan(bd("1000.00"), List.of(card("1000.00", "   ")));

        assertThat(plan.payments().get(0).getReferenceNo()).isNull();
    }

    @Test
    void exchangeOfEqualValue_nothingToPay() {
        var plan = PaymentPlanner.plan(bd("0.00"), List.of());

        assertThat(plan.payments()).isEmpty();
        assertThat(plan.change()).isEqualByComparingTo("0.00");
    }

    @Test
    void cashLessThanDue_isRejected() {
        assertThatThrownBy(() -> PaymentPlanner.plan(bd("1000.00"), List.of(cash("999.99"))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("less than");
    }

    @Test
    void noPaymentsButSomethingDue_isRejected() {
        assertThatThrownBy(() -> PaymentPlanner.plan(bd("1000.00"), List.of()))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void cardMoreThanDue_isRejected() {
        assertThatThrownBy(() -> PaymentPlanner.plan(bd("1000.00"), List.of(card("1000.01", null))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("more than");
    }

    @Test
    void sameMethodTwice_isRejected() {
        assertThatThrownBy(() -> PaymentPlanner.plan(bd("1000.00"), List.of(cash("500.00"), cash("500.00"))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("twice");
    }

    @Test
    void cashGivenWhenCardAlreadyCoversEverything_isRejected() {
        assertThatThrownBy(() -> PaymentPlanner.plan(bd("1000.00"), List.of(card("1000.00", null), cash("100.00"))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("not needed");
    }

    @Test
    void cashGivenWhenNothingIsDue_isRejected() {
        assertThatThrownBy(() -> PaymentPlanner.plan(bd("0.00"), List.of(cash("100.00"))))
                .isInstanceOf(BusinessRuleException.class);
    }
}