package com.pos.backend.report;

import com.pos.backend.common.exception.BusinessRuleException;
import com.pos.backend.report.ReportRepository.*;
import com.pos.backend.report.dto.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Read-only. WHO may call these (ADMIN only) is enforced by the Controller.
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReportService {

    private static final int MAX_DAYS = 366;
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    private final ReportRepository reportRepository;

    // [start, end): both dates are inclusive for the caller, so end = (to + 1 day) at midnight
    private record Period(LocalDateTime start, LocalDateTime end) {}

    // ---------------- SALES SUMMARY ----------------
    public SalesSummaryResponse salesSummary(LocalDate from, LocalDate to) {
        Period p = period(from, to);

        SalesTotals sales = reportRepository.salesTotals(p.start(), p.end());
        ReturnTotals returns = reportRepository.returnTotals(p.start(), p.end());

        BigDecimal gross = money(sales.getTotal());
        BigDecimal credit = money(returns.getCredited());

        BigDecimal cash = ZERO, card = ZERO, other = ZERO;
        for (MethodTotal m : reportRepository.paymentTotals(p.start(), p.end())) {
            switch (m.getMethod()) {
                case "CASH" -> cash = money(m.getAmount());
                case "CARD" -> card = money(m.getAmount());
                default -> other = other.add(money(m.getAmount()));
            }
        }

        return SalesSummaryResponse.builder()
                .from(from).to(to)
                .saleCount(sales.getSaleCount())
                .subtotal(money(sales.getSubtotal()))
                .discount(money(sales.getDiscount()))
                .grossSales(gross)
                .exchangeCount(returns.getReturnCount())
                .returnsCredit(credit)
                .netSales(gross.subtract(credit))
                .cashReceived(cash)
                .cardReceived(card)
                .otherReceived(other)
                .build();
    }

    // ---------------- TOP PRODUCTS ----------------
    public List<TopProductResponse> topProducts(LocalDate from, LocalDate to, int limit) {
        Period p = period(from, to);
        int safeLimit = Math.clamp(limit, 1, 100);

        return reportRepository.topProducts(p.start(), p.end(), safeLimit).stream()
                .map(r -> TopProductResponse.builder()
                        .productId(r.getProductId())
                        .productName(r.getProductName())
                        .productSku(r.getProductSku())
                        .unitsSold(r.getUnitsSold())
                        .netRevenue(money(r.getNetRevenue()))
                        .build())
                .toList();
    }

    // ---------------- LOW STOCK ----------------
    public List<LowStockResponse> lowStock() {
        return reportRepository.lowStock().stream()
                .map(r -> LowStockResponse.builder()
                        .productId(r.getProductId())
                        .sku(r.getSku())
                        .name(r.getName())
                        .categoryName(r.getCategoryName())
                        .stockQuantity(r.getStockQuantity())
                        .minimumStock(r.getMinimumStock())
                        .shortage(r.getMinimumStock() - r.getStockQuantity())
                        .build())
                .toList();
    }

    // ---------------- DAILY SALES ----------------
    // One row for EVERY day of the period (days without sales are zeros), ready for a chart.
    public List<DailySalesResponse> dailySales(LocalDate from, LocalDate to) {
        Period p = period(from, to);

        Map<String, DaySales> sales = new HashMap<>();
        reportRepository.dailySales(p.start(), p.end()).forEach(d -> sales.put(d.getDay(), d));
        Map<String, BigDecimal> credits = new HashMap<>();
        reportRepository.dailyCredits(p.start(), p.end()).forEach(d -> credits.put(d.getDay(), money(d.getCredited())));

        return from.datesUntil(to.plusDays(1))
                .map(day -> {
                    String key = day.toString();   // yyyy-MM-dd
                    DaySales s = sales.get(key);
                    BigDecimal gross = s == null ? ZERO : money(s.getTotal());
                    BigDecimal credit = credits.getOrDefault(key, ZERO);
                    return DailySalesResponse.builder()
                            .date(day)
                            .saleCount(s == null ? 0 : s.getSaleCount())
                            .grossSales(gross)
                            .returnsCredit(credit)
                            .netSales(gross.subtract(credit))
                            .build();
                })
                .toList();
    }

    // ---------------- PROFIT ----------------
    public ProfitReportResponse profit(LocalDate from, LocalDate to) {
        Period p = period(from, to);

        BigDecimal gross = money(reportRepository.salesTotals(p.start(), p.end()).getTotal());
        BigDecimal credit = money(reportRepository.returnTotals(p.start(), p.end()).getCredited());
        BigDecimal netSales = gross.subtract(credit);

        // cost of what was sold, minus the cost of returned items that went back on the shelf
        BigDecimal cost = money(reportRepository.costOfItemsSold(p.start(), p.end()))
                .subtract(money(reportRepository.costOfItemsRestocked(p.start(), p.end())));

        BigDecimal profit = netSales.subtract(cost);
        BigDecimal margin = netSales.signum() > 0
                ? profit.multiply(BigDecimal.valueOf(100)).divide(netSales, 2, RoundingMode.HALF_UP)
                : null;

        return ProfitReportResponse.builder()
                .from(from).to(to)
                .netSales(netSales)
                .costOfGoods(cost)
                .profit(profit)
                .marginPercent(margin)
                .build();
    }

    // ---------------- helpers ----------------
    private Period period(LocalDate from, LocalDate to) {
        if (from.isAfter(to)) {
            throw new BusinessRuleException("'from' must not be after 'to'");
        }
        if (from.datesUntil(to.plusDays(1)).count() > MAX_DAYS) {
            throw new BusinessRuleException("The period can be at most " + MAX_DAYS + " days");
        }
        return new Period(from.atStartOfDay(), to.plusDays(1).atStartOfDay());
    }

    // SUM() of an empty set can come back with a different scale: always show 2 decimals
    private BigDecimal money(BigDecimal value) {
        return value == null ? ZERO : value.setScale(2, RoundingMode.HALF_UP);
    }
}