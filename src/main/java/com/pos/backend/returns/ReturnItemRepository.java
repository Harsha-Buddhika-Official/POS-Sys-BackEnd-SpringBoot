package com.pos.backend.returns;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.UUID;

public interface ReturnItemRepository extends Repository<ReturnItem, UUID> {

    // How much has already been credited for this sale line (needed so the LAST partial
    // return takes exactly the remainder and cents never go missing)
    @Query("""
            SELECT COALESCE(SUM(r.creditedAmount), 0)
            FROM ReturnItem r
            WHERE r.saleItem.id = :saleItemId
            """)
    BigDecimal sumCreditedBySaleItemId(@Param("saleItemId") UUID saleItemId);
}