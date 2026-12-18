package com.pos.backend.stockmovement;

import java.time.LocalDateTime;
import java.util.UUID;

public record StockMovementResponse(
        UUID id, UUID productId, String productName, String sku,
        int changeQty, StockMovementReason reason,
        UUID saleId, UUID returnId, String note,
        String createdByName, LocalDateTime createdAt) {

    static StockMovementResponse from(StockMovement m) {
        return new StockMovementResponse(
                m.getId(), m.getProduct().getId(), m.getProduct().getName(), m.getProduct().getSku(),
                m.getChangeQty(), m.getReason(), m.getSaleId(), m.getReturnId(), m.getNote(),
                m.getCreatedBy().getFullName(), m.getCreatedAt());
    }
}