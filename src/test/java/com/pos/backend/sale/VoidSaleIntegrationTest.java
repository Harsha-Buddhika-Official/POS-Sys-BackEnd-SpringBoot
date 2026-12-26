package com.pos.backend.sale;

import com.pos.backend.AbstractIntegrationTest;
import com.pos.backend.TestData;
import com.pos.backend.common.exception.BusinessRuleException;
import com.pos.backend.common.exception.ResourceNotFoundException;
import com.pos.backend.payment.PaymentMethod;
import com.pos.backend.receipt.ReceiptService;
import com.pos.backend.receipt.dto.ReceiptResponse;
import com.pos.backend.report.ReportService;
import com.pos.backend.report.dto.SalesSummaryResponse;
import com.pos.backend.returns.ReturnReason;
import com.pos.backend.returns.ReturnService;
import com.pos.backend.returns.dto.CreateExchangeRequest;
import com.pos.backend.returns.dto.ReturnResponse;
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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Voiding = cancelling a sale made by mistake. Prices:  A = 1000, B = 1500.
class VoidSaleIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private SaleService saleService;

    @Autowired
    private ShiftService shiftService;

    @Autowired
    private ReturnService returnService;

    @Autowired
    private ReceiptService receiptService;

    @Autowired
    private ReportService reportService;

    @Autowired
    private JdbcTemplate jdbc;

    private TestData data;
    private UUID cashier;
    private UUID admin;
    private UUID a;   // price 1000
    private UUID b;   // price 1500

    @BeforeEach
    void setUp() {
        data = new TestData(jdbc);
        data.reset();
        data.cashDrawer(false);
        cashier = data.user("cashier1", "CASHIER");
        admin = data.user("admin1", "ADMIN");
        UUID category = data.category("Mouse");
        a = data.product(category, "MOU-000001", "Mouse A", "600.00", "1000.00", 10);
        b = data.product(category, "MOU-000002", "Mouse B", "900.00", "1500.00", 10);
        shiftService.openShift(cashier, new OpenShiftRequest(null));
    }

    // ---------------- what a void does ----------------

    @Test
    void void_marksTheSale_putsTheStockBack_andKeepsTheHistory() {
        SaleResponse sale = sell(3, "3000.00");
        assertThat(data.stock(a)).isEqualTo(7);

        SaleResponse voided = saleService.voidSale(sale.getId(), admin, "  Wrong   item scanned ");

        assertThat(voided.getStatus()).isEqualTo("VOIDED");
        assertThat(voided.getVoidReason()).isEqualTo("Wrong item scanned");   // trimmed, spaces collapsed
        assertThat(voided.getVoidedByName()).isNotNull();
        assertThat(voided.getVoidedAt()).isNotNull();
        assertThat(data.stock(a)).isEqualTo(10);   // everything is back on the shelf

        // who voided it is stored on the sale
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT status, void_reason, voided_by FROM sales WHERE id = ?", sale.getId());
        assertThat(row.get("status")).isEqualTo("VOIDED");
        assertThat(row.get("voided_by")).isEqualTo(admin);

        // the stock history says WHY the stock went up, linked to the sale
        Map<String, Object> voidMovement = jdbc.queryForMap(
                "SELECT change_qty, sale_id FROM stock_movements WHERE reason = 'VOID'");
        assertThat(voidMovement.get("change_qty")).isEqualTo(3);
        assertThat(voidMovement.get("sale_id")).isEqualTo(sale.getId());

        // nothing is erased: the original SALE movement is still there (-3, then +3)
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM stock_movements WHERE sale_id = ?", Long.class, sale.getId())).isEqualTo(2);
        assertThat(data.count("sales")).isEqualTo(1);
        assertThat(data.count("sale_items")).isEqualTo(1);
    }

    @Test
    void voidedSale_isLeftOutOfTheReports() {
        SaleResponse sale = sell(4, "4000.00");
        LocalDate today = LocalDate.now();

        SalesSummaryResponse before = reportService.salesSummary(today, today);
        assertThat(before.getSaleCount()).isEqualTo(1);
        assertThat(before.getNetSales()).isEqualByComparingTo("4000.00");

        saleService.voidSale(sale.getId(), admin, "Customer left");

        SalesSummaryResponse after = reportService.salesSummary(today, today);
        assertThat(after.getSaleCount()).isZero();
        assertThat(after.getNetSales()).isEqualByComparingTo("0.00");
        assertThat(after.getCashReceived()).isEqualByComparingTo("0.00");
    }

    @Test
    void voidedCashSale_isNotInTheDrawerCheck() {
        jdbc.update("DELETE FROM shifts");   // the shift opened in setUp has no cash counting
        data.cashDrawer(true);
        ShiftResponse shift = shiftService.openShift(cashier, new OpenShiftRequest(new BigDecimal("5000.00")));
        SaleResponse sale = sell(4, "4000.00");

        saleService.voidSale(sale.getId(), admin, "Wrong customer");
        shiftService.closeShift(shift.getId(), cashier, Role.CASHIER, new CloseShiftRequest(new BigDecimal("5000.00")));

        ShiftResponse seenByOwner = shiftService.getShift(shift.getId(), admin, Role.ADMIN);
        assertThat(seenByOwner.getExpectedCash()).isEqualByComparingTo("5000.00");   // the voided 4000 is not counted
        assertThat(seenByOwner.getCashDifference()).isEqualByComparingTo("0.00");
    }

    @Test
    void voidedSale_receiptShowsItWasVoided() {
        SaleResponse sale = sell(1, "1000.00");
        saleService.voidSale(sale.getId(), admin, "Entered twice");

        ReceiptResponse receipt = receiptService.printReceipt(sale.getId(), cashier, Role.CASHIER);

        assertThat(receipt.getSale().getStatus()).isEqualTo("VOIDED");
        assertThat(receipt.getSale().getVoidReason()).isEqualTo("Entered twice");
    }

    // ---------------- when a void is NOT allowed ----------------

    @Test
    void cannotVoidTwice_andTheStockIsPutBackOnlyOnce() {
        SaleResponse sale = sell(3, "3000.00");
        saleService.voidSale(sale.getId(), admin, "Mistake");

        assertThatThrownBy(() -> saleService.voidSale(sale.getId(), admin, "Mistake again"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("already voided");

        assertThat(data.stock(a)).isEqualTo(10);   // not 13
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM stock_movements WHERE reason = 'VOID'", Long.class)).isEqualTo(1);
    }

    @Test
    void afterTheShiftIsClosed_theSaleCannotBeVoided() {
        SaleResponse sale = sell(3, "3000.00");
        ShiftResponse shift = shiftService.getCurrentShift(cashier).orElseThrow();
        shiftService.closeShift(shift.getId(), cashier, Role.CASHIER, new CloseShiftRequest(null));

        assertThatThrownBy(() -> saleService.voidSale(sale.getId(), admin, "Too late"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("closed");

        assertThat(data.stock(a)).isEqualTo(7);   // unchanged
        assertThat(jdbc.queryForObject("SELECT status FROM sales WHERE id = ?", String.class, sale.getId()))
                .isEqualTo("COMPLETED");
    }

    @Test
    void aSaleThatHasReturns_cannotBeVoided() {
        SaleResponse sale = sell(2, "2000.00");
        exchange(sale, 1, b, 1, "500.00");   // 1 x A comes back, 1 x B goes out

        assertThatThrownBy(() -> saleService.voidSale(sale.getId(), admin, "Mistake"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("already returned");
        assertThat(jdbc.queryForObject("SELECT status FROM sales WHERE id = ?", String.class, sale.getId()))
                .isEqualTo("COMPLETED");
    }

    @Test
    void anExchangeSale_cannotBeVoided() {
        SaleResponse sale = sell(2, "2000.00");
        ReturnResponse r = exchange(sale, 1, b, 1, "500.00");
        long salesBefore = data.count("sales");

        assertThatThrownBy(() -> saleService.voidSale(r.getExchangeSale().getId(), admin, "Mistake"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("exchange sale");

        assertThat(data.count("sales")).isEqualTo(salesBefore);
        assertThat(data.stock(b)).isEqualTo(9);   // the replacement item is still with the customer
    }

    @Test
    void unknownSale_isNotFound() {
        assertThatThrownBy(() -> saleService.voidSale(UUID.randomUUID(), admin, "Mistake"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // ---------------- two admins at the same moment ----------------

    @Test
    void theSameSaleVoidedTwiceAtOnce_stockIsPutBackOnlyOnce() throws Exception {
        SaleResponse sale = sell(3, "3000.00");
        UUID admin2 = data.user("admin2", "ADMIN");

        int threads = 2;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);

        List<Future<Boolean>> results = new ArrayList<>();
        for (UUID who : List.of(admin, admin2)) {
            results.add(pool.submit(() -> {
                ready.countDown();
                go.await();
                try {
                    saleService.voidSale(sale.getId(), who, "Mistake");
                    return true;
                } catch (BusinessRuleException e) {
                    return false;   // "already voided"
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
        assertThat(data.stock(a)).isEqualTo(10);   // 10 - 3 + 3, NOT 13
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM stock_movements WHERE reason = 'VOID'", Long.class)).isEqualTo(1);
    }

    // ---------------- helpers ----------------

    // sells units of A (price 1000) for cash
    private SaleResponse sell(int units, String cashHanded) {
        return saleService.createSale(cashier, new CreateSaleRequest(
                null,
                List.of(new CreateSaleRequest.Item(a, units, null)),
                List.of(new CreateSaleRequest.Payment(PaymentMethod.CASH, new BigDecimal(cashHanded), null))));
    }

    // one unit-line of the sale comes back; newProduct goes out; the customer pays the difference in cash
    private ReturnResponse exchange(SaleResponse sale, int returnQty, UUID newProduct, int newQty, String cashHanded) {
        return returnService.createExchange(cashier, new CreateExchangeRequest(
                sale.getId(),
                ReturnReason.CUSTOMER_CHANGED_MIND,
                List.of(new CreateExchangeRequest.ReturnedItem(sale.getItems().get(0).getId(), returnQty)),
                List.of(new CreateSaleRequest.Item(newProduct, newQty, null)),
                null,
                List.of(new CreateSaleRequest.Payment(PaymentMethod.CASH, new BigDecimal(cashHanded), null))));
    }
}