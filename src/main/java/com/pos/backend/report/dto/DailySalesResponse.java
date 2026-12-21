package com.pos.backend.report.dto;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Builder
public class DailySalesResponse {
    private LocalDate date;
    private long saleCount;
    private BigDecimal grossSales;
    private BigDecimal returnsCredit;
    private BigDecimal netSales;
}