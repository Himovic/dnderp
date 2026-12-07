-- A payment line pays every due invoice of a supplier: the list of references has no upper bound (rule 1).
ALTER TABLE treasury.payment_order_line ALTER COLUMN reference TYPE TEXT;
