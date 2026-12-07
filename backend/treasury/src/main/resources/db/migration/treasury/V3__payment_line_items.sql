-- Every open item paid by a payment line, so that the payment letters all of them (one line per supplier).
CREATE TABLE treasury.payment_order_line_item (
    line_id           UUID NOT NULL REFERENCES treasury.payment_order_line (id),
    open_item_line_id UUID NOT NULL,
    PRIMARY KEY (line_id, open_item_line_id)
);
