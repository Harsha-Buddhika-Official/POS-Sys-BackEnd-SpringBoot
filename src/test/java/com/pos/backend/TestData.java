package com.pos.backend;

import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.UUID;

// Inserts test rows with plain SQL, so tests do not depend on the entity classes.
public final class TestData {

    private final JdbcTemplate jdbc;

    public TestData(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // empties every business table (the Flyway history is NOT touched)
    public void reset() {
        jdbc.execute("""
                TRUNCATE receipt_prints, return_items, returns, payments, sale_items, sales,
                         stock_movements, shifts, products, categories, customers, users,
                         invoice_counters, store_settings
                CASCADE
                """);
    }

    public UUID user(String username, String role) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO users (id, username, password_hash, full_name, role, status, created_at, updated_at)
                VALUES (?, ?, 'not-a-real-hash', ?, ?, 'ACTIVE', now(), now())
                """, id, username, "Test " + username, role);
        return id;
    }

    public UUID category(String name) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO categories (id, name, status) VALUES (?, ?, 'ACTIVE')", id, name);
        return id;
    }

    public UUID product(UUID categoryId, String sku, String name, String cost, String price, int stock) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO products (id, sku, name, category_id, cost_price, selling_price,
                                      stock_quantity, minimum_stock, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, 0, 'ACTIVE')
                """, id, sku, name, categoryId, new BigDecimal(cost), new BigDecimal(price), stock);
        return id;
    }

    // the store's cash drawer setting (the single store_settings row is created if missing)
    public void cashDrawer(boolean enabled) {
        int updated = jdbc.update("UPDATE store_settings SET cash_drawer_enabled = ?", enabled);
        if (updated == 0) {
            jdbc.update("INSERT INTO store_settings (store_name, cash_drawer_enabled) VALUES ('Test Store', ?)", enabled);
        }
    }

    public int stock(UUID productId) {
        return jdbc.queryForObject("SELECT stock_quantity FROM products WHERE id = ?", Integer.class, productId);
    }

    public long count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Long.class);
    }
}