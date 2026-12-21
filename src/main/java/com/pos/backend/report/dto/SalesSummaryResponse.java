package com.pos.backend.report.dto;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Builder
public class SalesSummaryResponse {
    private LocalDate from;
    private LocalDate to;

    private long saleCount;          // completed sales in the period (exchange sales included)
    private BigDecimal subtotal;     // before discounts
    private BigDecimal discount;
    private BigDecimal grossSales;   // sum of sale totals (after discounts)

    private long exchangeCount;
    private BigDecimal returnsCredit;   // value of items brought back in the period

    private BigDecimal netSales;        // grossSales - returnsCredit

    // money actually received (should add up to netSales)
    private BigDecimal cashReceived;
    private BigDecimal cardReceived;
    private BigDecimal otherReceived;
}