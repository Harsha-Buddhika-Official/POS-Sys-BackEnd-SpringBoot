package com.pos.backend.returns.dto;

import com.pos.backend.returns.ReturnReason;
import com.pos.backend.sale.dto.SaleResponse;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Getter
@Builder
public class ReturnResponse {
    private UUID id;
    private UUID saleId;
    private String originalInvoiceNo;
    private ReturnReason reason;
    private String cashierName;

    private List<ReturnItemResponse> items;      // what came back
    private boolean restockedToStock;            // false for DEFECTIVE (items are not put back on the shelf)

    private BigDecimal totalCredited;            // value of the returned items
    private BigDecimal exchangeTotal;            // value of the new items
    private BigDecimal amountPaid;               // exchangeTotal - totalCredited (the difference the customer paid)

    private SaleResponse exchangeSale;           // the new sale (its invoice is what gets printed)
    private LocalDateTime createdAt;
}