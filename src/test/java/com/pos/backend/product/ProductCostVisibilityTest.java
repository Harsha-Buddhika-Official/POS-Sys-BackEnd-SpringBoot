package com.pos.backend.product;

import com.pos.backend.AbstractIntegrationTest;
import com.pos.backend.TestData;
import com.pos.backend.product.dto.ProductResponse;
import com.pos.backend.user.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

// The cost price (what the shop paid) is for the owner's eyes only.
class ProductCostVisibilityTest extends AbstractIntegrationTest {

    @Autowired
    private ProductService productService;

    @Autowired
    private JdbcTemplate jdbc;

    private UUID productId;
    private UUID categoryId;

    @BeforeEach
    void setUp() {
        TestData data = new TestData(jdbc);
        data.reset();
        categoryId = data.category("Mouse");
        productId = data.product(categoryId, "MOU-000001", "Logitech G102", "600.00", "1000.00", 5);
        jdbc.update("UPDATE products SET barcode = '200123456789' WHERE id = ?", productId);
    }

    @Test
    void cashier_doesNotSeeTheCostPrice_anywhere() {
        assertThat(productService.getProduct(productId, Role.CASHIER).getCostPrice()).isNull();
        assertThat(productService.getByBarcode("200123456789", Role.CASHIER).getCostPrice()).isNull();

        assertThat(productService.getProducts(null, Role.CASHIER))
                .allSatisfy(p -> assertThat(p.getCostPrice()).isNull());
        assertThat(productService.getProducts(categoryId, Role.CASHIER))
                .allSatisfy(p -> assertThat(p.getCostPrice()).isNull());
        assertThat(productService.getSellableProducts(null, Role.CASHIER))
                .allSatisfy(p -> assertThat(p.getCostPrice()).isNull());
        assertThat(productService.getInStockProducts(null, Role.CASHIER))
                .allSatisfy(p -> assertThat(p.getCostPrice()).isNull());
    }

    @Test
    void cashier_stillSeesWhatTheSaleScreenNeeds() {
        ProductResponse p = productService.getProduct(productId, Role.CASHIER);

        assertThat(p.getName()).isEqualTo("Logitech G102");
        assertThat(p.getSku()).isEqualTo("MOU-000001");
        assertThat(p.getBarcode()).isEqualTo("200123456789");
        assertThat(p.getSellingPrice()).isEqualByComparingTo("1000.00");
        assertThat(p.getStockQuantity()).isEqualTo(5);
    }

    @Test
    void admin_seesTheCostPrice() {
        assertThat(productService.getProduct(productId, Role.ADMIN).getCostPrice()).isEqualByComparingTo("600.00");
        assertThat(productService.getByBarcode("200123456789", Role.ADMIN).getCostPrice()).isEqualByComparingTo("600.00");
        assertThat(productService.getProducts(null, Role.ADMIN))
                .allSatisfy(p -> assertThat(p.getCostPrice()).isEqualByComparingTo("600.00"));
    }
}