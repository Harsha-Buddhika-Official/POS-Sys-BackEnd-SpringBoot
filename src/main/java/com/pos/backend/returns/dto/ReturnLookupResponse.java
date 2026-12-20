package com.pos.backend.returns.dto;

import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

// What the return screen shows after the cashier enters an invoice number
@Getter
@Builder
public class ReturnLookupResponse {
    private UUID saleId;
    private String invoiceNo;
    private String customerName;           // null for walk-in
    private LocalDateTime soldAt;
    private LocalDateTime returnDeadline;  // soldAt + the return window
    private boolean returnable;            // false = the screen blocks the return
    private String notReturnableReason;    // why (null when returnable)
    private List<ReturnLookupItemResponse> items;
}