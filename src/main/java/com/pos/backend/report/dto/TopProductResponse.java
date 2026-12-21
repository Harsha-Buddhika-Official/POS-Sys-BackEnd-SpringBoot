package com.pos.backend.report.dto;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.util.UUID;

@Getter
@Builder
public class TopProductResponse {
    private UUID productId;
    private String productName;
    private String productSku;
    private long unitsSold;          // net of returned units
    private BigDecimal netRevenue;   // net of the credit given back
}