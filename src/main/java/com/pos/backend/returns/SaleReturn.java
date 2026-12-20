package com.pos.backend.returns;

import com.pos.backend.sale.Sale;
import com.pos.backend.user.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "returns")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SaleReturn {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    // the ORIGINAL sale the items came from
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sale_id", nullable = false, updatable = false)
    private Sale sale;

    // the NEW sale (the replacement items)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "exchange_sale_id", nullable = false, updatable = false)
    private Sale exchangeSale;

    // the cashier who handled the return
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30, updatable = false)
    private ReturnReason reason;

    @Column(nullable = false, length = 20)
    private String status;   // COMPLETED (the only value the DB allows)

    @Column(name = "total_credited_amount", nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal totalCreditedAmount;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @OneToMany(mappedBy = "saleReturn", cascade = CascadeType.ALL)
    @Builder.Default
    private List<ReturnItem> items = new ArrayList<>();

    public void addItem(ReturnItem item) {
        items.add(item);
        item.setSaleReturn(this);
    }
}