package com.pos.backend.sale;

import com.pos.backend.customer.Customer;
import com.pos.backend.shift.Shift;
import com.pos.backend.user.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "sales")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Sale {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "invoice_no", nullable = false, length = 50, updatable = false)
    private String invoiceNo;

    // null = walk-in customer
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id")
    private Customer customer;

    // the cashier who made the sale
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shift_id", nullable = false, updatable = false)
    private Shift shift;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal subtotal;   // sum of items' gross amounts (qty x unit price)

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal discount;   // sum of items' discounts

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal total;      // subtotal - discount = what the customer pays

    @Column(name = "payment_status", nullable = false, length = 20)
    private String paymentStatus;  // PENDING / PAID / FAILED

    @Column(nullable = false, length = 20)
    private String status;         // COMPLETED / VOIDED

    // filled only when the sale is voided (the database enforces: voided <=> all three are set)
    @Column(name = "void_reason", length = 255)
    private String voidReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "voided_by")
    private User voidedBy;

    @Column(name = "voided_at")
    private LocalDateTime voidedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @OneToMany(mappedBy = "sale", cascade = CascadeType.ALL)
    @Builder.Default
    private List<SaleItem> items = new ArrayList<>();

    // keeps both sides of the relationship in sync
    public void addItem(SaleItem item) {
        items.add(item);
        item.setSale(this);
    }
}