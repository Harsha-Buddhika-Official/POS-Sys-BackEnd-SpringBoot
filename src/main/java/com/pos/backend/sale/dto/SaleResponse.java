package com.pos.backend.sale.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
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

    // Only filled for a voided sale (left out of the JSON otherwise)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String voidReason;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String voidedByName;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private LocalDateTime voidedAt;
}