package com.pos.backend.report;

import com.pos.backend.sale.Sale;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

// Read-only aggregate queries (native SQL).
// Every period is [start, end): start inclusive, end EXCLUSIVE (the Service passes "end date + 1 day").
// The aliases are quoted because PostgreSQL lowercases unquoted ones, which would break the projection names.
public interface ReportRepository extends Repository<Sale, UUID> {

    // ---------- projections ----------
    interface SalesTotals {
        Long getSaleCount();
        BigDecimal getSubtotal();
        BigDecimal getDiscount();
        BigDecimal getTotal();
    }

    interface ReturnTotals {
        Long getReturnCount();
        BigDecimal getCredited();
    }

    interface MethodTotal {
        String getMethod();
        BigDecimal getAmount();
    }

    interface TopProductRow {
        UUID getProductId();
        String getProductName();
        String getProductSku();
        Long getUnitsSold();
        BigDecimal getNetRevenue();
    }

    interface LowStockRow {
        UUID getProductId();
        String getSku();
        String getName();
        String getCategoryName();
        Integer getStockQuantity();
        Integer getMinimumStock();
    }

    interface DaySales {
        String getDay();   // yyyy-MM-dd
        Long getSaleCount();
        BigDecimal getTotal();
    }

    interface DayCredit {
        String getDay();
        BigDecimal getCredited();
    }

    // ---------- sales summary ----------
    @Query(value = """
            SELECT COUNT(*)                       AS "saleCount",
                   COALESCE(SUM(subtotal), 0)     AS "subtotal",
                   COALESCE(SUM(discount), 0)     AS "discount",
                   COALESCE(SUM(total), 0)        AS "total"
            FROM sales
            WHERE status = 'COMPLETED' AND created_at >= :start AND created_at < :end
            """, nativeQuery = true)
    SalesTotals salesTotals(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Query(value = """
            SELECT COUNT(*)                                 AS "returnCount",
                   COALESCE(SUM(total_credited_amount), 0)  AS "credited"
            FROM returns
            WHERE status = 'COMPLETED' AND created_at >= :start AND created_at < :end
            """, nativeQuery = true)
    ReturnTotals returnTotals(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    // money received, per method (CASH / CARD / OTHER)
    @Query(value = """
            SELECT p.method AS "method", COALESCE(SUM(p.amount), 0) AS "amount"
            FROM payments p
            JOIN sales s ON s.id = p.sale_id
            WHERE s.status = 'COMPLETED' AND p.status = 'COMPLETED'
              AND s.created_at >= :start AND s.created_at < :end
            GROUP BY p.method
            """, nativeQuery = true)
    List<MethodTotal> paymentTotals(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    // ---------- top products ----------
    @Query(value = """
            SELECT p.id AS "productId", p.name AS "productName", p.sku AS "productSku",
                   SUM(i.quantity - i.returned_quantity)                AS "unitsSold",
                   SUM(i.line_total - COALESCE(c.credited, 0))          AS "netRevenue"
            FROM sale_items i
            JOIN sales s    ON s.id = i.sale_id
            JOIN products p ON p.id = i.product_id
            LEFT JOIN (SELECT sale_item_id, SUM(credited_amount) AS credited
                       FROM return_items GROUP BY sale_item_id) c ON c.sale_item_id = i.id
            WHERE s.status = 'COMPLETED' AND s.created_at >= :start AND s.created_at < :end
            GROUP BY p.id, p.name, p.sku
            HAVING SUM(i.quantity - i.returned_quantity) > 0
            ORDER BY "unitsSold" DESC, "netRevenue" DESC
            LIMIT :limit
            """, nativeQuery = true)
    List<TopProductRow> topProducts(@Param("start") LocalDateTime start,
                                    @Param("end") LocalDateTime end,
                                    @Param("limit") int limit);

    // ---------- low stock ----------
    @Query(value = """
            SELECT p.id AS "productId", p.sku AS "sku", p.name AS "name", c.name AS "categoryName",
                   p.stock_quantity AS "stockQuantity", p.minimum_stock AS "minimumStock"
            FROM products p
            JOIN categories c ON c.id = p.category_id
            WHERE p.status = 'ACTIVE' AND p.stock_quantity <= p.minimum_stock
            ORDER BY (p.stock_quantity - p.minimum_stock) ASC, p.name ASC
            """, nativeQuery = true)
    List<LowStockRow> lowStock();

    // ---------- daily sales ----------
    @Query(value = """
            SELECT TO_CHAR(created_at, 'YYYY-MM-DD') AS "day",
                   COUNT(*)                          AS "saleCount",
                   COALESCE(SUM(total), 0)           AS "total"
            FROM sales
            WHERE status = 'COMPLETED' AND created_at >= :start AND created_at < :end
            GROUP BY 1
            ORDER BY 1
            """, nativeQuery = true)
    List<DaySales> dailySales(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Query(value = """
            SELECT TO_CHAR(created_at, 'YYYY-MM-DD')        AS "day",
                   COALESCE(SUM(total_credited_amount), 0)  AS "credited"
            FROM returns
            WHERE status = 'COMPLETED' AND created_at >= :start AND created_at < :end
            GROUP BY 1
            ORDER BY 1
            """, nativeQuery = true)
    List<DayCredit> dailyCredits(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    // ---------- profit ----------
    // cost of everything sold in the period (cost price frozen at sale time)
    @Query(value = """
            SELECT COALESCE(SUM(i.unit_cost * i.quantity), 0)
            FROM sale_items i
            JOIN sales s ON s.id = i.sale_id
            WHERE s.status = 'COMPLETED' AND s.created_at >= :start AND s.created_at < :end
            """, nativeQuery = true)
    BigDecimal costOfItemsSold(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    // cost of returned items that went back on the shelf (DEFECTIVE ones did not, so they stay a loss)
    @Query(value = """
            SELECT COALESCE(SUM(si.unit_cost * ri.quantity_returned), 0)
            FROM return_items ri
            JOIN returns r      ON r.id = ri.return_id
            JOIN sale_items si  ON si.id = ri.sale_item_id
            WHERE r.status = 'COMPLETED' AND r.reason <> 'DEFECTIVE'
              AND r.created_at >= :start AND r.created_at < :end
            """, nativeQuery = true)
    BigDecimal costOfItemsRestocked(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);
}