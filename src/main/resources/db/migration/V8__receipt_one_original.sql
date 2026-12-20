CREATE UNIQUE INDEX ux_receipt_prints_one_original
    ON receipt_prints (sale_id)
    WHERE print_type = 'ORIGINAL';