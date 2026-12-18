ALTER TABLE stock_movements ADD COLUMN note VARCHAR(255);

ALTER TABLE stock_movements
    ADD CONSTRAINT chk_stock_movements_adjustment_note
        CHECK (reason <> 'ADJUSTMENT' OR (note IS NOT NULL AND length(btrim(note)) > 0));