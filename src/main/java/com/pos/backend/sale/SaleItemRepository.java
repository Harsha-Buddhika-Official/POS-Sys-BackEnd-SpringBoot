package com.pos.backend.sale;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface SaleItemRepository extends Repository<SaleItem, UUID> {

    // Atomic: counts the returned units only while returned + qty <= quantity sold.
    // 0 rows updated = already returned (e.g. two returns at the same moment).
    // No clearAutomatically: the sale/items loaded in this transaction must stay attached.
    @Modifying(flushAutomatically = true)
    @Query("""
            UPDATE SaleItem i
            SET i.returnedQuantity = i.returnedQuantity + :qty
            WHERE i.id = :id AND i.returnedQuantity + :qty <= i.quantity
            """)
    int increaseReturnedQuantity(@Param("id") UUID id, @Param("qty") int qty);
}