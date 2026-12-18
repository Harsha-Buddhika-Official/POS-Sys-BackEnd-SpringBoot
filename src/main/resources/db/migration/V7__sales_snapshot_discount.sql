-- sale_items: name/sku snapshot + per-item discount + final line amount
ALTER TABLE sale_items
    ADD COLUMN product_name VARCHAR(150) NOT NULL,
    ADD COLUMN product_sku  VARCHAR(50)  NOT NULL,
    ADD COLUMN discount     NUMERIC(19,2) NOT NULL DEFAULT 0,
    ADD COLUMN line_total   NUMERIC(19,2) NOT NULL;

ALTER TABLE sale_items
    ADD CONSTRAINT chk_sale_items_discount_range
        CHECK (discount >= 0 AND discount <= subtotal),
    ADD CONSTRAINT chk_sale_items_line_total_math
        CHECK (subtotal - discount = line_total);

-- Daily running number for invoice_no (INV-20261218-0001)
CREATE TABLE invoice_counters (
                                  counter_date DATE    PRIMARY KEY,
                                  last_number  INTEGER NOT NULL CHECK (last_number >= 0)
);\