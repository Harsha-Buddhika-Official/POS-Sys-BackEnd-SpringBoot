package com.pos.backend.sale.dto;

import com.pos.backend.payment.PaymentMethod;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.util.UUID;

@Getter
@Builder
public class PaymentResponse {
    private UUID id;
    private PaymentMethod method;
    private BigDecimal amount;     // net amount kept (for CASH, change already deducted)
    private String status;
    private String referenceNo;
}