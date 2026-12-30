package com.pos.backend.returns;

import com.pos.backend.AbstractIntegrationTest;
import com.pos.backend.TestData;
import com.pos.backend.common.exception.BusinessRuleException;
import com.pos.backend.common.exception.ResourceNotFoundException;
import com.pos.backend.payment.PaymentMethod;
import com.pos.backend.returns.dto.CreateExchangeRequest;
import com.pos.backend.returns.dto.ReturnLookupResponse;
import com.pos.backend.returns.dto.ReturnResponse;
import com.pos.backend.sale.SaleService;
import com.pos.backend.sale.dto.CreateSaleRequest;
import com.pos.backend.sale.dto.SaleResponse;
import com.pos.backend.shift.ShiftService;
import com.pos.backend.shift.dto.CloseShiftRequest;
import com.pos.backend.shift.dto.OpenShiftRequest;
import com.pos.backend.shift.dto.ShiftResponse;
import com.pos.backend.user.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Exchange = items come back, other items go out. Prices:  A = 1000, B = 1500, CHEAP = 500.
class ReturnIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private ReturnService returnService;

    @Autowired
    private SaleService saleService;

    @Autowired
    private ShiftService shiftService;

    @Autowired
    private JdbcTemplate jdbc;

    private TestData data;
    private UUID cashier;
    private UUID category;
    private UUID a;       // price 1000
    private UUID b;       // price 1500
    private UUID cheap;   // price 500

    @BeforeEach
    void setUp() {
        data = new TestData(jdbc);
        data.reset();
        data.cashDrawer(false);
        cashier = data.user("cashier1", "CASHIER");
        category = data.category("Mouse");
        a = data.product(category, "MOU-000001", "Mouse A", "600.00", "1000.00", 10);
        b = data.product(category, "MOU-000002", "Mouse B", "900.00", "1500.00", 10);
        cheap = data.product(category, "MOU-000003", "Cheap", "200.00", "500.00", 10);
        shiftService.openShift(cashier, new OpenShiftRequest(null));
    }

    // ---------------- the money ----------------

    @Test
    void moreExpensiveItem_customerPaysOnlyTheDifference() {
        SaleResponse original = sellCash(cashier, a, 2, "2000.00");

        // 1 x A (1000) comes back, 1 x B (1500) goes out, the customer pays 500
        ReturnResponse r = exchange(cashier, original, 1, ReturnReason.CUSTOMER_CHANGED_MIND, b, 1, "500.00");

        assertThat(r.getTotalCredited()).isEqualByComparingTo("1000.00");
        assertThat(r.getExchangeTotal()).isEqualByComparingTo("1500.00");
        assertThat(r.getAmountPaid()).isEqualByComparingTo("500.00");
        assertThat(r.isRestockedToStock()).isTrue();

        assertThat(data.stock(a)).isEqualTo(9);   // 10 - 2 sold + 1 back
        assertThat(data.stock(b)).isEqualTo(9);

        // the customer paid only the difference on the exchange sale
        BigDecimal paid = jdbc.queryForObject(
                "SELECT SUM(amount) FROM payments WHERE sale_id = ?", BigDecimal.class, r.getExchangeSale().getId());
        assertThat(paid).isEqualByComparingTo("500.00");

        // the line is marked as returned, and the stock history says why stock went up
        assertThat(returned(original.getItems().get(0).getId())).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT change_qty FROM stock_movements WHERE reason = 'RETURN' AND return_id = ?",
                Integer.class, r.getId())).isEqualTo(1);

        // the return record points at both sales
        assertThat(jdbc.queryForObject(
                "SELECT exchange_sale_id FROM returns WHERE id = ?", UUID.class, r.getId()))
                .isEqualTo(r.getExchangeSale().getId());
    }

    @Test
    void equalValue_nothingToPay() {
        SaleResponse original = sellCash(cashier, a, 2, "2000.00");

        ReturnResponse r = exchange(cashier, original, 1, ReturnReason.WRONG_ITEM, a, 1, null);

        assertThat(r.getAmountPaid()).isEqualByComparingTo("0.00");
        assertThat(r.getExchangeSale().getPayments()).isEmpty();
        assertThat(data.stock(a)).isEqualTo(8);   // 10 - 2 + 1 - 1
    }

    @Test
    void cheaperItem_isRejected_andEverythingIsRolledBack() {
        SaleResponse original = sellCash(cashier, a, 2, "2000.00");

        // 1000 comes back, only 500 goes out: not allowed
        assertThatThrownBy(() -> exchange(cashier, original, 1, ReturnReason.CUSTOMER_CHANGED_MIND, cheap, 1, null))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("at least as much");

        // the stock was put back BEFORE the check failed: it must have been rolled back too
        assertThat(data.stock(a)).isEqualTo(8);
        assertThat(data.stock(cheap)).isEqualTo(10);
        assertThat(returned(original.getItems().get(0).getId())).isZero();
        assertThat(data.count("returns")).isZero();
        assertThat(data.count("return_items")).isZero();
        assertThat(data.count("sales")).isEqualTo(1);   // only the original sale
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM stock_movements WHERE reason = 'RETURN'", Long.class)).isZero();
    }

    @Test
    void partialReturns_creditsAddUpToExactlyWhatWasPaid() {
        UUID c = data.product(category, "MOU-000004", "Cents", "10.00", "40.00", 10);
        UUID e = data.product(category, "MOU-000005", "Expensive", "50.00", "100.00", 20);
        SaleResponse original = sellCash(cashier, c, 3, "120.00");
        UUID line = original.getItems().get(0).getId();

        // an older sale with a manual 20.00 discount on the line: the customer paid 100.00 for 3 units
        jdbc.update("UPDATE sale_items SET discount = 20.00, line_total = 100.00 WHERE id = ?", line);
        jdbc.update("UPDATE sales SET discount = 20.00, total = 100.00 WHERE id = ?", original.getId());
        jdbc.update("UPDATE payments SET amount = 100.00 WHERE sale_id = ?", original.getId());

        // one unit back, three times, each time for an item worth 100.00
        exchange(cashier, original, line, 1, ReturnReason.OTHER, e, 1, "100.00");
        exchange(cashier, original, line, 1, ReturnReason.OTHER, e, 1, "100.00");
        exchange(cashier, original, line, 1, ReturnReason.OTHER, e, 1, "100.00");

        List<BigDecimal> credits = jdbc.queryForList("""
                SELECT ri.credited_amount FROM return_items ri
                JOIN returns r ON r.id = ri.return_id
                WHERE ri.sale_item_id = ? ORDER BY r.created_at
                """, BigDecimal.class, line);
        assertThat(credits).hasSize(3);
        assertThat(credits.get(0)).isEqualByComparingTo("33.33");
        assertThat(credits.get(1)).isEqualByComparingTo("33.33");
        assertThat(credits.get(2)).isEqualByComparingTo("33.34");   // the last unit takes the remainder

        BigDecimal total = jdbc.queryForObject(
                "SELECT SUM(credited_amount) FROM return_items WHERE sale_item_id = ?", BigDecimal.class, line);
        assertThat(total).isEqualByComparingTo("100.00");
    }

    // ---------------- defective items ----------------

    @Test
    void defectiveItems_doNotGoBackOnTheShelf() {
        SaleResponse original = sellCash(cashier, a, 2, "2000.00");

        ReturnResponse r = exchange(cashier, original, 1, ReturnReason.DEFECTIVE, b, 1, "500.00");

        assertThat(r.isRestockedToStock()).isFalse();
        assertThat(data.stock(a)).isEqualTo(8);   // NOT 9
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM stock_movements WHERE reason = 'RETURN'", Long.class)).isZero();
        // but the unit still counts as returned (it can't be returned twice)
        assertThat(returned(original.getItems().get(0).getId())).isEqualTo(1);
    }

    // ---------------- rules ----------------

    @Test
    void cannotReturnMoreThanWasBought() {
        SaleResponse original = sellCash(cashier, a, 2, "2000.00");

        assertThatThrownBy(() -> exchange(cashier, original, 3, ReturnReason.OTHER, b, 3, "9999.00"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Only 2");

        // return both units, then one more
        exchange(cashier, original, 2, ReturnReason.OTHER, b, 2, "1000.00");
        assertThatThrownBy(() -> exchange(cashier, original, 1, ReturnReason.OTHER, b, 1, "500.00"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Only 0");
    }

    @Test
    void afterSevenDays_theSaleCannotBeReturned() {
        SaleResponse original = sellCash(cashier, a, 2, "2000.00");
        jdbc.update("UPDATE sales SET created_at = now() - interval '8 days' WHERE id = ?", original.getId());

        ReturnLookupResponse lookup = returnService.lookup(original.getInvoiceNo());
        assertThat(lookup.isReturnable()).isFalse();
        assertThat(lookup.getNotReturnableReason()).contains("7 days");

        assertThatThrownBy(() -> exchange(cashier, original, 1, ReturnReason.OTHER, b, 1, "500.00"))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(data.stock(a)).isEqualTo(8);
    }

    @Test
    void anItemFromAnotherSale_isRejected() {
        SaleResponse first = sellCash(cashier, a, 1, "1000.00");
        SaleResponse second = sellCash(cashier, a, 1, "1000.00");
        UUID lineOfSecondSale = second.getItems().get(0).getId();

        assertThatThrownBy(() -> exchange(cashier, first, lineOfSecondSale, 1, ReturnReason.OTHER, b, 1, "500.00"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("does not belong");
    }

    @Test
    void lookup_showsWhatCanStillBeReturned() {
        SaleResponse original = sellCash(cashier, a, 3, "3000.00");
        exchange(cashier, original, 1, ReturnReason.OTHER, b, 1, "500.00");

        ReturnLookupResponse lookup = returnService.lookup(original.getInvoiceNo());

        assertThat(lookup.isReturnable()).isTrue();
        assertThat(lookup.getItems()).hasSize(1);
        assertThat(lookup.getItems().get(0).getQuantity()).isEqualTo(3);
        assertThat(lookup.getItems().get(0).getReturnedQuantity()).isEqualTo(1);
        assertThat(lookup.getItems().get(0).getReturnableQuantity()).isEqualTo(2);
    }

    @Test
    void anyCashierCanTakeTheReturn_notOnlyTheOneWhoSold() {
        UUID cashier2 = data.user("cashier2", "CASHIER");
        shiftService.openShift(cashier2, new OpenShiftRequest(null));
        SaleResponse original = sellCash(cashier, a, 2, "2000.00");

        ReturnResponse r = exchange(cashier2, original, 1, ReturnReason.CUSTOMER_CHANGED_MIND, b, 1, "500.00");

        assertThat(r.getExchangeSale().getCashierId()).isEqualTo(cashier2);   // the exchange is cashier2's sale
        assertThat(original.getCashierId()).isEqualTo(cashier);
    }

    // ---------------- the drawer ----------------

    @Test
    void shiftCashCheck_countsOnlyTheDifferencePaid_notTheValueOfTheReturnedItem() {
        jdbc.update("DELETE FROM shifts");   // the shift opened in setUp has no cash counting
        data.cashDrawer(true);
        UUID admin = data.user("admin1", "ADMIN");
        ShiftResponse shift = shiftService.openShift(cashier, new OpenShiftRequest(new BigDecimal("5000.00")));

        SaleResponse original = sellCash(cashier, a, 2, "2000.00");                                  // +2000
        exchange(cashier, original, 1, ReturnReason.CUSTOMER_CHANGED_MIND, b, 1, "500.00");          // +500 (1000 was credit, not cash)

        shiftService.closeShift(
                shift.getId(), cashier, Role.CASHIER, new CloseShiftRequest(new BigDecimal("7500.00")));
        // the expected cash is hidden from the cashier: look at it as the owner
        ShiftResponse seenByOwner = shiftService.getShift(shift.getId(), admin, Role.ADMIN);

        assertThat(seenByOwner.getExpectedCash()).isEqualByComparingTo("7500.00");   // 5000 + 2000 + 500
        assertThat(seenByOwner.getCashDifference()).isEqualByComparingTo("0.00");
    }

    // ---------------- two returns at the same moment ----------------

    @Test
    void theSameUnitReturnedTwiceAtOnce_onlyOneSucceeds() throws Exception {
        SaleResponse original = sellCash(cashier, a, 1, "1000.00");
        UUID line = original.getItems().get(0).getId();

        int threads = 2;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);

        List<Future<Boolean>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            results.add(pool.submit(() -> {
                ready.countDown();
                go.await();
                try {
                    exchange(cashier, original, line, 1, ReturnReason.OTHER, b, 1, "500.00");
                    return true;
                } catch (BusinessRuleException e) {
                    return false;   // "already returned"
                }
            }));
        }
        ready.await();
        go.countDown();

        long successes = 0;
        for (Future<Boolean> f : results) {
            if (f.get(30, TimeUnit.SECONDS)) {
                successes++;
            }
        }
        pool.shutdown();

        assertThat(successes).isEqualTo(1);
        assertThat(returned(line)).isEqualTo(1);
        assertThat(data.count("returns")).isEqualTo(1);
        assertThat(data.stock(a)).isEqualTo(10);   // 10 - 1 sold + 1 back (ONCE)
        assertThat(data.stock(b)).isEqualTo(9);    // only one replacement item went out
        assertThat(data.count("sales")).isEqualTo(2);   // the original + ONE exchange sale
    }

    // ---------------- helpers ----------------

    private SaleResponse sellCash(UUID user, UUID product, int units, String cashHanded) {
        return saleService.createSale(user, new CreateSaleRequest(
                null,
                List.of(new CreateSaleRequest.Item(product, units)),
                List.of(new CreateSaleRequest.Payment(PaymentMethod.CASH, new BigDecimal(cashHanded), null))));
    }

    // returns the first line of the original sale
    private ReturnResponse exchange(UUID user, SaleResponse original, int returnQty, ReturnReason reason,
                                    UUID newProduct, int newQty, String cashHanded) {
        return exchange(user, original, original.getItems().get(0).getId(), returnQty, reason,
                newProduct, newQty, cashHanded);
    }

    // cashHanded == null means "no payment" (the two values are equal)
    private ReturnResponse exchange(UUID user, SaleResponse original, UUID lineId, int returnQty,
                                    ReturnReason reason, UUID newProduct, int newQty, String cashHanded) {
        List<CreateSaleRequest.Payment> payments = (cashHanded == null)
                ? List.of()
                : List.of(new CreateSaleRequest.Payment(PaymentMethod.CASH, new BigDecimal(cashHanded), null));
        return returnService.createExchange(user, new CreateExchangeRequest(
                original.getId(),
                reason,
                List.of(new CreateExchangeRequest.ReturnedItem(lineId, returnQty)),
                List.of(new CreateSaleRequest.Item(newProduct, newQty)),
                null,
                payments));
    }

    private int returned(UUID saleItemId) {
        return jdbc.queryForObject("SELECT returned_quantity FROM sale_items WHERE id = ?", Integer.class, saleItemId);
    }
}