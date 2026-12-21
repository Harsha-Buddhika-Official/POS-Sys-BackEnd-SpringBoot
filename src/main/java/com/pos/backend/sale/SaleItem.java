package com.pos.backend.sale;

import com.pos.backend.product.Product;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "sale_items")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SaleItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sale_id", nullable = false)
    private Sale sale;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false, updatable = false)
    private Product product;

    // Snapshot: the name/sku at the time of sale (reprinted receipts never change)
    @Column(name = "product_name", nullable = false, length = 150, updatable = false)
    private String productName;

    @Column(name = "product_sku", nullable = false, length = 50, updatable = false)
    private String productSku;

    @Column(nullable = false, updatable = false)
    private int quantity;

    @Column(name = "returned_quantity", nullable = false)
    private int returnedQuantity;   // changed later by the Returns module

    @Column(name = "unit_price", nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal unitPrice;   // frozen at sale time

    @Column(nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal subtotal;    // quantity x unitPrice (gross)

    @Column(nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal discount;    // rupees off this whole line

    @Column(name = "line_total", nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal lineTotal;   // subtotal - discount

    @Column(name = "unit_cost", nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal unitCost;   // cost price frozen at sale time (for profit reports)
}