package com.pos.backend.sale.dto;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.util.UUID;

@Getter
@Builder
public class SaleItemResponse {
    private UUID id;
    private UUID productId;
    private String productName;   // snapshot at sale time
    private String productSku;    // snapshot at sale time
    private int quantity;
    private int returnedQuantity;
    private BigDecimal unitPrice;
    private BigDecimal subtotal;  // quantity x unitPrice
    private BigDecimal discount;
    private BigDecimal lineTotal; // subtotal - discount
}