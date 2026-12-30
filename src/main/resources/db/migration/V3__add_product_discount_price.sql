ALTER TABLE products
    ADD COLUMN discount_type VARCHAR(20),
ADD COLUMN discount_value NUMERIC(19,2);

ALTER TABLE products
    ADD CONSTRAINT chk_products_discount_type
        CHECK (
            discount_type IS NULL
                OR discount_type IN ('PERCENTAGE', 'FIXED')
            );

ALTER TABLE products
    ADD CONSTRAINT chk_products_discount_value
        CHECK (
            discount_value IS NULL
                OR discount_value > 0
            );

ALTER TABLE products
    ADD CONSTRAINT chk_products_discount_pair
        CHECK (
            (discount_type IS NULL AND discount_value IS NULL)
                OR
            (discount_type IS NOT NULL AND discount_value IS NOT NULL)
            );

ALTER TABLE products
    ADD CONSTRAINT chk_products_discount_range
        CHECK (
            (discount_type IS DISTINCT FROM 'PERCENTAGE' OR discount_value < 100)
                AND
            (discount_type IS DISTINCT FROM 'FIXED' OR discount_value < selling_price)
            );