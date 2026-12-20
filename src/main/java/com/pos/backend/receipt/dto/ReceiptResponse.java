package com.pos.backend.receipt.dto;

import com.pos.backend.receipt.ReceiptPrintType;
import com.pos.backend.sale.dto.SaleResponse;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

// Everything the frontend needs to draw/print the receipt
@Getter
@Builder
public class ReceiptResponse {
    private ReceiptPrintType printType;   // ORIGINAL / REPRINT (the frontend marks reprints on paper)
    private LocalDateTime printedAt;

    // from store settings (null if the settings are not configured yet)
    private String storeName;
    private String storeAddress;
    private String storePhone;
    private String footerText;

    private SaleResponse sale;   // invoice, items (snapshots), discounts, payments
}