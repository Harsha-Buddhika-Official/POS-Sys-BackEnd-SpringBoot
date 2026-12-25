-- Who voided a sale, why and when
ALTER TABLE sales
    ADD COLUMN void_reason VARCHAR(255),
    ADD COLUMN voided_by   UUID REFERENCES users(id),
    ADD COLUMN voided_at   TIMESTAMP;

-- A voided sale always says why, who and when; a normal sale has none of them
ALTER TABLE sales
    ADD CONSTRAINT chk_sales_void_audit CHECK (
        (status = 'VOIDED'
            AND void_reason IS NOT NULL AND length(btrim(void_reason)) > 0
            AND voided_by IS NOT NULL
            AND voided_at IS NOT NULL)
            OR
        (status <> 'VOIDED'
            AND void_reason IS NULL AND voided_by IS NULL AND voided_at IS NULL)
        );

-- Stock history: a new reason VOID (stock goes back up because a sale was cancelled).
-- Like SALE, it is linked to the sale.
ALTER TABLE stock_movements
DROP CONSTRAINT chk_stock_movements_reason,
    DROP CONSTRAINT chk_stock_movements_reference;

ALTER TABLE stock_movements
    ADD CONSTRAINT chk_stock_movements_reason
        CHECK (reason IN ('INITIAL', 'RESTOCK', 'SALE', 'RETURN', 'ADJUSTMENT', 'VOID')),
    ADD CONSTRAINT chk_stock_movements_reference
        CHECK (
            (reason IN ('SALE', 'VOID') AND sale_id IS NOT NULL AND return_id IS NULL)
            OR (reason = 'RETURN' AND return_id IS NOT NULL AND sale_id IS NULL)
            OR (reason IN ('INITIAL', 'RESTOCK', 'ADJUSTMENT') AND sale_id IS NULL AND return_id IS NULL)
        );