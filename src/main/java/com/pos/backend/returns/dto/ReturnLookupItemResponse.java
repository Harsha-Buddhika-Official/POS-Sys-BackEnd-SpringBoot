package com.pos.backend.returns.dto;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.util.UUID;

@Getter
@Builder
public class ReturnLookupItemResponse {
    private UUID saleItemId;          // the id the exchange request must send
    private UUID productId;
    private String productName;
    private String productSku;
    private int quantity;             // sold
    private int returnedQuantity;     // already returned earlier
    private int returnableQuantity;   // quantity - returnedQuantity
    private BigDecimal lineTotal;     // what the customer paid for this line
    private BigDecimal paidPerUnit;   // lineTotal / quantity (for display only)
    private BigDecimal creditedSoFar;
}