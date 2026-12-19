package com.pos.backend.sale.dto;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Getter
@Builder
public class SaleResponse {
    private UUID id;
    private String invoiceNo;
    private String status;          // COMPLETED / VOIDED
    private String paymentStatus;   // PENDING / PAID / FAILED

    private UUID customerId;        // null for walk-in
    private String customerName;    // null for walk-in
    private UUID cashierId;
    private String cashierName;
    private UUID shiftId;

    private BigDecimal subtotal;
    private BigDecimal discount;
    private BigDecimal total;

    private List<SaleItemResponse> items;
    private List<PaymentResponse> payments;

    // Only filled in the response of the checkout call (it is not stored in the database)
    private BigDecimal changeGiven;

    private LocalDateTime createdAt;
}