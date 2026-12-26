package com.pos.backend.shift;

import com.pos.backend.AbstractIntegrationTest;
import com.pos.backend.TestData;
import com.pos.backend.common.exception.BusinessRuleException;
import com.pos.backend.common.exception.ResourceNotFoundException;
import com.pos.backend.payment.PaymentMethod;
import com.pos.backend.sale.SaleService;
import com.pos.backend.sale.dto.CreateSaleRequest;
import com.pos.backend.shift.dto.CloseShiftRequest;
import com.pos.backend.shift.dto.OpenShiftRequest;
import com.pos.backend.shift.dto.ShiftResponse;
import com.pos.backend.user.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// The drawer check at the end of a shift:  expected cash = opening cash + CASH payments of that shift.
// Blind close: the cashier who closes the shift never sees the expected cash, only the ADMIN does.
// Every product costs Rs. 1000, so "sell(4, ...)" is a sale of Rs. 4000.
class ShiftCloseIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private ShiftService shiftService;

    @Autowired
    private SaleService saleService;

    @Autowired
    private JdbcTemplate jdbc;

    private TestData data;
    private UUID cashier;
    private UUID admin;
    private UUID product;

    @BeforeEach
    void setUp() {
        data = new TestData(jdbc);
        data.reset();
        cashier = data.user("cashier1", "CASHIER");
        admin = data.user("admin1", "ADMIN");
        product = data.product(data.category("Mouse"), "MOU-000001", "Mouse", "600.00", "1000.00", 100);
    }

    // ---------------- the cash check (as the owner sees it) ----------------

    @Test
    void expectedCash_isOpeningCashPlusCashPaymentsOnly() {
        data.cashDrawer(true);
        ShiftResponse shift = shiftService.openShift(cashier, open("5000.00"));

        // cash sale of 4000: the customer hands over 5000, so only 4000 stays in the drawer
        sell(4, PaymentMethod.CASH, "5000.00");
        // card sale of 3000: never touches the drawer
        sell(3, PaymentMethod.CARD, "3000.00");

        ShiftResponse closed = shiftService.closeShift(shift.getId(), cashier, Role.CASHIER, close("9000.00"));

        assertThat(closed.getStatus()).isEqualTo("CLOSED");
        assertThat(closed.getClosedAt()).isNotNull();
        assertThat(asAdmin(closed).getExpectedCash()).isEqualByComparingTo("9000.00");   // 5000 + 4000
        assertThat(asAdmin(closed).getCashDifference()).isEqualByComparingTo("0.00");
    }

    @Test
    void cashShort_showsANegativeDifference() {
        data.cashDrawer(true);
        ShiftResponse shift = shiftService.openShift(cashier, open("5000.00"));
        sell(4, PaymentMethod.CASH, "4000.00");

        // 500 missing from the drawer
        ShiftResponse closed = shiftService.closeShift(shift.getId(), cashier, Role.CASHIER, close("8500.00"));

        assertThat(asAdmin(closed).getExpectedCash()).isEqualByComparingTo("9000.00");
        assertThat(asAdmin(closed).getCashDifference()).isEqualByComparingTo("-500.00");
    }

    @Test
    void cashOver_showsAPositiveDifference() {
        data.cashDrawer(true);
        ShiftResponse shift = shiftService.openShift(cashier, open("5000.00"));
        sell(4, PaymentMethod.CASH, "4000.00");

        ShiftResponse closed = shiftService.closeShift(shift.getId(), cashier, Role.CASHIER, close("9100.00"));

        assertThat(asAdmin(closed).getCashDifference()).isEqualByComparingTo("100.00");
    }

    @Test
    void voidedSales_areNotCounted() {
        data.cashDrawer(true);
        ShiftResponse shift = shiftService.openShift(cashier, open("5000.00"));
        sell(4, PaymentMethod.CASH, "4000.00");
        // before:  jdbc.update("UPDATE sales SET status = 'VOIDED'");
        jdbc.update("UPDATE sales SET status = 'VOIDED', void_reason = 'test', voided_by = ?, voided_at = now()", admin);
        ShiftResponse closed = shiftService.closeShift(shift.getId(), cashier, Role.CASHIER, close("5000.00"));

        assertThat(asAdmin(closed).getExpectedCash()).isEqualByComparingTo("5000.00");
    }

    @Test
    void salesOfAnotherShift_areNotCounted() {
        data.cashDrawer(true);
        UUID cashier2 = data.user("cashier2", "CASHIER");
        ShiftResponse mine = shiftService.openShift(cashier, open("5000.00"));
        shiftService.openShift(cashier2, open("2000.00"));

        saleService.createSale(cashier2, sale(10, PaymentMethod.CASH, "10000.00"));   // belongs to cashier2's shift
        sell(1, PaymentMethod.CASH, "1000.00");                                        // mine

        ShiftResponse closed = shiftService.closeShift(mine.getId(), cashier, Role.CASHIER, close("6000.00"));

        assertThat(asAdmin(closed).getExpectedCash()).isEqualByComparingTo("6000.00");   // 5000 + 1000, not + 11000
    }

    // ---------------- the cash drawer setting ----------------

    @Test
    void closingCash_isRequired_whenTheShiftWasOpenedWithCashCounting() {
        data.cashDrawer(true);
        ShiftResponse shift = shiftService.openShift(cashier, open("5000.00"));

        assertThatThrownBy(() -> shiftService.closeShift(shift.getId(), cashier, Role.CASHIER, close(null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Closing cash is required");
    }

    @Test
    void settingTurnedOffMidShift_theShiftStillClosesTheWayItWasOpened() {
        data.cashDrawer(true);
        ShiftResponse shift = shiftService.openShift(cashier, open("5000.00"));
        data.cashDrawer(false);   // the owner changes the setting while the shift is open

        assertThatThrownBy(() -> shiftService.closeShift(shift.getId(), cashier, Role.CASHIER, close(null)))
                .isInstanceOf(BusinessRuleException.class);

        ShiftResponse closed = shiftService.closeShift(shift.getId(), cashier, Role.CASHIER, close("5000.00"));
        assertThat(asAdmin(closed).getExpectedCash()).isEqualByComparingTo("5000.00");
    }

    @Test
    void drawerOff_noCashFiguresAreKept() {
        data.cashDrawer(false);
        ShiftResponse shift = shiftService.openShift(cashier, open(null));
        sell(2, PaymentMethod.CASH, "2000.00");

        ShiftResponse closed = shiftService.closeShift(shift.getId(), cashier, Role.CASHIER, close(null));

        assertThat(closed.getStatus()).isEqualTo("CLOSED");
        assertThat(closed.getOpeningCash()).isNull();
        assertThat(asAdmin(closed).getExpectedCash()).isNull();
        assertThat(asAdmin(closed).getCashDifference()).isNull();
    }

    // ---------------- blind close ----------------

    @Test
    void cashier_closingTheShift_doesNotSeeExpectedCashOrTheDifference() {
        data.cashDrawer(true);
        ShiftResponse shift = shiftService.openShift(cashier, open("5000.00"));
        sell(4, PaymentMethod.CASH, "4000.00");

        ShiftResponse closed = shiftService.closeShift(shift.getId(), cashier, Role.CASHIER, close("8500.00"));

        assertThat(closed.getStatus()).isEqualTo("CLOSED");
        assertThat(closed.getClosingCash()).isEqualByComparingTo("8500.00");   // what the cashier counted
        assertThat(closed.getExpectedCash()).isNull();
        assertThat(closed.getCashDifference()).isNull();
    }

    @Test
    void cashier_doesNotSeeThemInTheirHistoryEither() {
        data.cashDrawer(true);
        ShiftResponse shift = shiftService.openShift(cashier, open("5000.00"));
        sell(4, PaymentMethod.CASH, "4000.00");
        shiftService.closeShift(shift.getId(), cashier, Role.CASHIER, close("8500.00"));

        assertThat(shiftService.getMyShifts(cashier, Role.CASHIER))
                .hasSize(1)
                .allSatisfy(s -> {
                    assertThat(s.getExpectedCash()).isNull();
                    assertThat(s.getCashDifference()).isNull();
                });

        ShiftResponse single = shiftService.getShift(shift.getId(), cashier, Role.CASHIER);
        assertThat(single.getExpectedCash()).isNull();
        assertThat(single.getCashDifference()).isNull();
    }

    @Test
    void admin_seesTheFiguresEverywhere_andTheyAreStillStored() {
        data.cashDrawer(true);
        ShiftResponse shift = shiftService.openShift(cashier, open("5000.00"));
        sell(4, PaymentMethod.CASH, "4000.00");
        shiftService.closeShift(shift.getId(), cashier, Role.CASHIER, close("8500.00"));

        ShiftResponse single = shiftService.getShift(shift.getId(), admin, Role.ADMIN);
        assertThat(single.getExpectedCash()).isEqualByComparingTo("9000.00");
        assertThat(single.getCashDifference()).isEqualByComparingTo("-500.00");

        assertThat(shiftService.getAllShifts()).hasSize(1)
                .allSatisfy(s -> assertThat(s.getCashDifference()).isEqualByComparingTo("-500.00"));

        // hidden from the cashier, but saved in the database for the owner's reports
        assertThat(jdbc.queryForObject("SELECT expected_cash FROM shifts", BigDecimal.class))
                .isEqualByComparingTo("9000.00");
    }

    // ---------------- who can close, and when ----------------

    @Test
    void oneOpenShiftPerUser() {
        data.cashDrawer(false);
        shiftService.openShift(cashier, open(null));

        assertThatThrownBy(() -> shiftService.openShift(cashier, open(null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("already have an open shift");
    }

    @Test
    void aClosedShiftCannotBeClosedAgain() {
        data.cashDrawer(false);
        ShiftResponse shift = shiftService.openShift(cashier, open(null));
        shiftService.closeShift(shift.getId(), cashier, Role.CASHIER, close(null));

        assertThatThrownBy(() -> shiftService.closeShift(shift.getId(), cashier, Role.CASHIER, close(null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("already closed");
    }

    @Test
    void aCashierCannotCloseSomeoneElsesShift_butAnAdminCan() {
        data.cashDrawer(false);
        UUID other = data.user("cashier2", "CASHIER");
        ShiftResponse shift = shiftService.openShift(cashier, open(null));

        // looks like "not found", so the shift's existence is not revealed
        assertThatThrownBy(() -> shiftService.closeShift(shift.getId(), other, Role.CASHIER, close(null)))
                .isInstanceOf(ResourceNotFoundException.class);

        ShiftResponse closed = shiftService.closeShift(shift.getId(), admin, Role.ADMIN, close(null));
        assertThat(closed.getStatus()).isEqualTo("CLOSED");
    }

    @Test
    void noSaleCanBeMadeAfterTheShiftIsClosed() {
        data.cashDrawer(false);
        ShiftResponse shift = shiftService.openShift(cashier, open(null));
        shiftService.closeShift(shift.getId(), cashier, Role.CASHIER, close(null));

        assertThatThrownBy(() -> sell(1, PaymentMethod.CASH, "1000.00"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("shift");
        assertThat(data.count("sales")).isZero();
    }

    // ---------------- helpers ----------------

    // what the owner sees: the cash figures are hidden from the cashier who closed the shift
    private ShiftResponse asAdmin(ShiftResponse shift) {
        return shiftService.getShift(shift.getId(), admin, Role.ADMIN);
    }

    private OpenShiftRequest open(String openingCash) {
        return new OpenShiftRequest(openingCash == null ? null : new BigDecimal(openingCash));
    }

    private CloseShiftRequest close(String closingCash) {
        return new CloseShiftRequest(closingCash == null ? null : new BigDecimal(closingCash));
    }

    private CreateSaleRequest sale(int units, PaymentMethod method, String amount) {
        return new CreateSaleRequest(
                null,
                List.of(new CreateSaleRequest.Item(product, units, null)),
                List.of(new CreateSaleRequest.Payment(method, new BigDecimal(amount), null)));
    }

    private void sell(int units, PaymentMethod method, String amount) {
        saleService.createSale(cashier, sale(units, method, amount));
    }
}