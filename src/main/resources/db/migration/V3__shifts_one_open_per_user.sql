CREATE UNIQUE INDEX ux_shifts_one_open_per_user
    ON shifts (user_id)
    WHERE status = 'OPEN';