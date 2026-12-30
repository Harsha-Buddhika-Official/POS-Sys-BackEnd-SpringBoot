package com.pos.backend.returns.dto;

import com.pos.backend.returns.ReturnReason;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Builder
public class ReturnSummaryResponse {
    private UUID id;
    private String originalInvoiceNo;
    private String exchangeInvoiceNo;
    private ReturnReason reason;
    private String cashierName;
    private BigDecimal totalCredited;
    private BigDecimal exchangeTotal;
    private BigDecimal amountPaid;
    private LocalDateTime createdAt;
}