package com.pos.backend.report.dto;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Builder
public class ProfitReportResponse {
    private LocalDate from;
    private LocalDate to;
    private BigDecimal netSales;
    private BigDecimal costOfGoods;
    private BigDecimal profit;
    private BigDecimal marginPercent;   // profit / netSales x 100 (null when there are no sales)
}