package com.pos.backend.returns;

import com.pos.backend.sale.SaleItem;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "return_items")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReturnItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "return_id", nullable = false)
    private SaleReturn saleReturn;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sale_item_id", nullable = false, updatable = false)
    private SaleItem saleItem;

    @Column(name = "quantity_returned", nullable = false, updatable = false)
    private int quantityReturned;

    @Column(name = "credited_amount", nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal creditedAmount;
}