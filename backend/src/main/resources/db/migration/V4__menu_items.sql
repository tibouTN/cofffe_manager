-- Step 4: Menu items and simple per-item inventory count.
-- Prices use NUMERIC(12,3) for Tunisian Dinar (millimes).

CREATE TABLE menu_items (
    id             BIGSERIAL PRIMARY KEY,
    name           TEXT NOT NULL,
    description    TEXT,
    category       TEXT NOT NULL,
    price_tnd      NUMERIC(12, 3) NOT NULL,
    stock_quantity INTEGER NOT NULL DEFAULT 0,
    available      BOOLEAN NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_menu_items_name_not_blank CHECK (char_length(btrim(name)) > 0),
    CONSTRAINT chk_menu_items_category CHECK (category IN ('COFFEE', 'TEA', 'COLD_DRINK', 'PASTRY', 'OTHER')),
    CONSTRAINT chk_menu_items_price_positive CHECK (price_tnd > 0),
    CONSTRAINT chk_menu_items_stock_non_negative CHECK (stock_quantity >= 0)
);

CREATE UNIQUE INDEX uq_menu_items_name_lower ON menu_items (LOWER(btrim(name)));
CREATE INDEX idx_menu_items_available_category ON menu_items (available, category);
