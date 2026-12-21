-- Cost price at the time of sale (so profit reports never change when a product's cost changes later)
ALTER TABLE sale_items ADD COLUMN unit_cost NUMERIC(19,2);

-- Test sales made before this column existed: use the product's current cost (only test data exists)
UPDATE sale_items si
SET unit_cost = p.cost_price
    FROM products p
WHERE p.id = si.product_id;

ALTER TABLE sale_items ALTER COLUMN unit_cost SET NOT NULL;
ALTER TABLE sale_items
    ADD CONSTRAINT chk_sale_items_unit_cost_nonneg CHECK (unit_cost >= 0);

-- A negative minimum stock makes no sense (the low stock report depends on it)
ALTER TABLE products
    ADD CONSTRAINT chk_products_minimum_stock_nonneg CHECK (minimum_stock >= 0);