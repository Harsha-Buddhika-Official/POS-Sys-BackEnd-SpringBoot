ALTER TABLE stock_movements
DROP CONSTRAINT chk_stock_movements_reason,
    DROP CONSTRAINT chk_stock_movements_reference;

ALTER TABLE stock_movements
    ADD CONSTRAINT chk_stock_movements_reason
        CHECK (reason IN ('INITIAL', 'RESTOCK', 'SALE', 'RETURN', 'ADJUSTMENT')),
    ADD CONSTRAINT chk_stock_movements_reference
        CHECK (
            (reason = 'SALE' AND sale_id IS NOT NULL AND return_id IS NULL)
            OR (reason = 'RETURN' AND return_id IS NOT NULL AND sale_id IS NULL)
            OR (reason IN ('INITIAL', 'RESTOCK', 'ADJUSTMENT')
                AND sale_id IS NULL AND return_id IS NULL)
        );