-- Step 5: Staff counter orders, server-calculated totals (7% TND tax),
-- and order item price/name snapshots.

CREATE TABLE orders (
    id               BIGSERIAL PRIMARY KEY,
    customer_id      BIGINT REFERENCES users (id),
    created_by_id    BIGINT NOT NULL REFERENCES users (id),
    status           TEXT NOT NULL,
    paid             BOOLEAN NOT NULL DEFAULT FALSE,
    paid_at          TIMESTAMPTZ,
    subtotal_tnd     NUMERIC(12, 3) NOT NULL,
    tax_tnd          NUMERIC(12, 3) NOT NULL,
    total_tnd        NUMERIC(12, 3) NOT NULL,
    notes            TEXT,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_orders_status CHECK (status IN ('PENDING', 'PREPARING', 'READY', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT chk_orders_subtotal_non_negative CHECK (subtotal_tnd >= 0),
    CONSTRAINT chk_orders_tax_non_negative CHECK (tax_tnd >= 0),
    CONSTRAINT chk_orders_total_equals_sum CHECK (total_tnd = subtotal_tnd + tax_tnd),
    CONSTRAINT chk_orders_paid_at_consistency CHECK (
        (paid = FALSE AND paid_at IS NULL) OR (paid = TRUE AND paid_at IS NOT NULL)
    )
);

CREATE TABLE order_items (
    id               BIGSERIAL PRIMARY KEY,
    order_id         BIGINT NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    menu_item_id     BIGINT NOT NULL REFERENCES menu_items (id),
    item_name        TEXT NOT NULL,
    unit_price_tnd   NUMERIC(12, 3) NOT NULL,
    quantity         INTEGER NOT NULL,
    line_total_tnd   NUMERIC(12, 3) NOT NULL,
    CONSTRAINT chk_order_items_quantity_positive CHECK (quantity > 0),
    CONSTRAINT chk_order_items_price_positive CHECK (unit_price_tnd > 0),
    CONSTRAINT chk_order_items_line_total CHECK (line_total_tnd = unit_price_tnd * quantity),
    CONSTRAINT uq_order_items_order_menu UNIQUE (order_id, menu_item_id)
);

CREATE INDEX idx_orders_customer_created ON orders (customer_id, created_at DESC);
CREATE INDEX idx_orders_status_created ON orders (status, created_at ASC);
