package com.pos.backend.sale;

import com.pos.backend.AbstractIntegrationTest;
import com.pos.backend.common.exception.BusinessRuleException;
import com.pos.backend.payment.PaymentMethod;
import com.pos.backend.sale.dto.CreateSaleRequest;
import com.pos.backend.sale.dto.SaleResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Real PostgreSQL (Testcontainers), real transactions. NOT @Transactional on purpose:
// we want the real commit / rollback behaviour of SaleService.createSale.
class CheckoutIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private SaleService saleService;

    @Autowired
    private JdbcTemplate jdbc;

    private UUID userId;
    private UUID categoryId;

    @BeforeEach
    void cleanDatabaseAndCreateCashier() {
        // flyway_schema_history is NOT touched
        jdbc.execute("""
                TRUNCATE receipt_prints, return_items, returns, payments, sale_items, sales,
                         stock_movements, shifts, products, categories, customers, users, invoice_counters
                CASCADE
                """);
        userId = insertUser("cashier1");
        categoryId = insertCategory("Mouse");
    }

    // ---------------- the happy path ----------------

    @Test
    void checkout_savesSale_takesStock_recordsMovementAndPayment() {
        openShift(userId);
        UUID product = insertProduct("MOU-000001", "Logitech G102", "600.00", "1000.00", 10);
        jdbc.update("UPDATE products SET discount_type = 'FIXED', discount_value = 100.00 WHERE id = ?", product);

        SaleResponse sale = saleService.createSale(userId, new CreateSaleRequest(
                null,
                List.of(new CreateSaleRequest.Item(product, 3)),   // 3 x (1000 - 100 off)
                List.of(new CreateSaleRequest.Payment(PaymentMethod.CASH, new BigDecimal("3000.00"), null))));

        // response
        assertThat(sale.getTotal()).isEqualByComparingTo("2700.00");
        assertThat(sale.getChangeGiven()).isEqualByComparingTo("300.00");
        assertThat(sale.getInvoiceNo()).matches("INV-\\d{8}-0001");

        // stock went down
        assertThat(stock(product)).isEqualTo(7);

        // one SALE movement (negative) linked to the sale
        Map<String, Object> movement = jdbc.queryForMap(
                "SELECT reason, change_qty, sale_id FROM stock_movements WHERE product_id = ?", product);
        assertThat(movement.get("reason")).isEqualTo("SALE");
        assertThat(movement.get("change_qty")).isEqualTo(-3);
        assertThat(movement.get("sale_id")).isEqualTo(sale.getId());

        // one payment: the NET cash kept (change already taken off)
        Map<String, Object> payment = jdbc.queryForMap(
                "SELECT method, amount FROM payments WHERE sale_id = ?", sale.getId());
        assertThat(payment.get("method")).isEqualTo("CASH");
        assertThat((BigDecimal) payment.get("amount")).isEqualByComparingTo("2700.00");

        // snapshots: name, price AND cost are frozen on the sale line
        Map<String, Object> line = jdbc.queryForMap(
                "SELECT product_name, product_sku, unit_price, unit_cost, discount, line_total FROM sale_items WHERE sale_id = ?",
                sale.getId());
        assertThat(line.get("product_name")).isEqualTo("Logitech G102");
        assertThat(line.get("product_sku")).isEqualTo("MOU-000001");
        assertThat((BigDecimal) line.get("unit_price")).isEqualByComparingTo("1000.00");
        assertThat((BigDecimal) line.get("unit_cost")).isEqualByComparingTo("600.00");
        assertThat((BigDecimal) line.get("discount")).isEqualByComparingTo("300.00");
        assertThat((BigDecimal) line.get("line_total")).isEqualByComparingTo("2700.00");
    }

    @Test
    void changingTheProductLater_doesNotChangeTheOldSale() {
        openShift(userId);
        UUID product = insertProduct("MOU-000001", "Logitech G102", "600.00", "1000.00", 10);
        SaleResponse sale = saleService.createSale(userId, simpleCashSale(product, 1, "1000.00"));

        jdbc.update("UPDATE products SET name = 'Renamed', selling_price = 5000.00, cost_price = 4000.00 WHERE id = ?", product);

        Map<String, Object> line = jdbc.queryForMap(
                "SELECT product_name, unit_price, unit_cost FROM sale_items WHERE sale_id = ?", sale.getId());
        assertThat(line.get("product_name")).isEqualTo("Logitech G102");
        assertThat((BigDecimal) line.get("unit_price")).isEqualByComparingTo("1000.00");
        assertThat((BigDecimal) line.get("unit_cost")).isEqualByComparingTo("600.00");
    }

    @Test
    void invoiceNumbersCountUpWithoutGaps() {
        openShift(userId);
        UUID product = insertProduct("MOU-000001", "Logitech G102", "600.00", "1000.00", 10);

        SaleResponse first = saleService.createSale(userId, simpleCashSale(product, 1, "1000.00"));
        SaleResponse second = saleService.createSale(userId, simpleCashSale(product, 1, "1000.00"));

        assertThat(first.getInvoiceNo()).endsWith("-0001");
        assertThat(second.getInvoiceNo()).endsWith("-0002");
    }

    // ---------------- all or nothing ----------------

    @Test
    void notEnoughStockForOneItem_savesNothingAtAll() {
        openShift(userId);
        UUID plenty = insertProduct("MOU-000001", "Plenty", "600.00", "1000.00", 10);
        UUID scarce = insertProduct("MOU-000002", "Scarce", "600.00", "1000.00", 5);

        // the first item is fine, the second wants more than the 5 in stock
        CreateSaleRequest request = new CreateSaleRequest(
                null,
                List.of(new CreateSaleRequest.Item(plenty, 1),
                        new CreateSaleRequest.Item(scarce, 99)),
                List.of(new CreateSaleRequest.Payment(PaymentMethod.CASH, new BigDecimal("500000.00"), null)));

        assertThatThrownBy(() -> saleService.createSale(userId, request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Not enough stock");

        // the good item's stock was NOT taken, and no row was written anywhere
        assertThat(stock(plenty)).isEqualTo(10);
        assertThat(stock(scarce)).isEqualTo(5);
        assertThat(count("sales")).isZero();
        assertThat(count("sale_items")).isZero();
        assertThat(count("payments")).isZero();
        assertThat(count("stock_movements")).isZero();
        // the invoice number was rolled back too (no gap)
        assertThat(count("invoice_counters")).isZero();
    }

    @Test
    void noOpenShift_isRejected_andNothingIsSaved() {
        UUID product = insertProduct("MOU-000001", "Logitech G102", "600.00", "1000.00", 10);

        assertThatThrownBy(() -> saleService.createSale(userId, simpleCashSale(product, 1, "1000.00")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("shift");

        assertThat(stock(product)).isEqualTo(10);
        assertThat(count("sales")).isZero();
    }

    @Test
    void paymentsLessThanTotal_isRejected_andStockIsUntouched() {
        openShift(userId);
        UUID product = insertProduct("MOU-000001", "Logitech G102", "600.00", "1000.00", 10);

        assertThatThrownBy(() -> saleService.createSale(userId, simpleCashSale(product, 1, "999.00")))
                .isInstanceOf(BusinessRuleException.class);

        assertThat(stock(product)).isEqualTo(10);
        assertThat(count("sales")).isZero();
    }

    @Test
    void inactiveProduct_isRejected() {
        openShift(userId);
        UUID product = insertProduct("MOU-000001", "Logitech G102", "600.00", "1000.00", 10);
        jdbc.update("UPDATE products SET status = 'INACTIVE' WHERE id = ?", product);

        assertThatThrownBy(() -> saleService.createSale(userId, simpleCashSale(product, 1, "1000.00")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("inactive");
    }

    // ---------------- no overselling ----------------

    @Test
    void fiveCashiersBuyTheLastItemAtTheSameTime_onlyOneSucceeds() throws Exception {
        openShift(userId);
        UUID product = insertProduct("MOU-000001", "Last one", "600.00", "1000.00", 1);

        int threads = 5;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);

        List<Future<Boolean>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            results.add(pool.submit(() -> {
                ready.countDown();
                go.await();   // everyone starts at the same moment
                try {
                    saleService.createSale(userId, simpleCashSale(product, 1, "1000.00"));
                    return true;
                } catch (BusinessRuleException e) {
                    return false;   // "Not enough stock"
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
        assertThat(stock(product)).isZero();               // never negative
        assertThat(count("sales")).isEqualTo(1);
        assertThat(count("stock_movements")).isEqualTo(1);
        assertThat(count("payments")).isEqualTo(1);
    }

    // ---------------- helpers ----------------

    private CreateSaleRequest simpleCashSale(UUID product, int quantity, String cashHanded) {
        return new CreateSaleRequest(
                null,
                List.of(new CreateSaleRequest.Item(product, quantity)),
                List.of(new CreateSaleRequest.Payment(PaymentMethod.CASH, new BigDecimal(cashHanded), null)));
    }

    private UUID insertUser(String username) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO users (id, username, password_hash, full_name, role, status, created_at, updated_at)
                VALUES (?, ?, 'not-a-real-hash', 'Test Cashier', 'CASHIER', 'ACTIVE', now(), now())
                """, id, username);
        return id;
    }

    private UUID insertCategory(String name) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO categories (id, name, status) VALUES (?, ?, 'ACTIVE')", id, name);
        return id;
    }

    private UUID insertProduct(String sku, String name, String cost, String price, int stock) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO products (id, sku, name, category_id, cost_price, selling_price,
                                      stock_quantity, minimum_stock, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, 0, 'ACTIVE')
                """, id, sku, name, categoryId, new BigDecimal(cost), new BigDecimal(price), stock);
        return id;
    }

    private void openShift(UUID user) {
        // cash drawer off in the test database (no store_settings row), so no opening cash
        jdbc.update("INSERT INTO shifts (id, user_id, status) VALUES (?, ?, 'OPEN')", UUID.randomUUID(), user);
    }

    private int stock(UUID product) {
        return jdbc.queryForObject("SELECT stock_quantity FROM products WHERE id = ?", Integer.class, product);
    }

    private long count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Long.class);
    }
}