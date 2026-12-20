package com.pos.backend.returns.dto;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.util.UUID;

@Getter
@Builder
public class ReturnItemResponse {
    private UUID saleItemId;
    private String productName;   // snapshot from the original sale
    private String productSku;
    private int quantityReturned;
    private BigDecimal creditedAmount;
}