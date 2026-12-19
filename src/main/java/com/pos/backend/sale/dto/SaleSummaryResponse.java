package com.pos.backend.sale.dto;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

// Light version for sales lists (no items/payments)
@Getter
@Builder
public class SaleSummaryResponse {
    private UUID id;
    private String invoiceNo;
    private String status;
    private String customerName;   // null for walk-in
    private String cashierName;
    private BigDecimal total;
    private LocalDateTime createdAt;
}