-- Step 6: Dynamic tables and reservations.
-- Table assignments are stored separately so one reservation can use multiple tables.

CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE tables (
    id         BIGSERIAL PRIMARY KEY,
    seats      INTEGER NOT NULL,
    active     BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_tables_seats CHECK (seats BETWEEN 1 AND 8)
);

CREATE INDEX idx_tables_active_seats ON tables (active, seats);

-- Initial product default: 8 tables, 4 with 4 seats and 4 with 6 seats.
INSERT INTO tables (seats)
VALUES (4), (4), (4), (4), (6), (6), (6), (6);

CREATE TABLE reservations (
    id               BIGSERIAL PRIMARY KEY,
    customer_id      BIGINT REFERENCES users (id),
    created_by_id    BIGINT NOT NULL REFERENCES users (id),
    status           TEXT NOT NULL,
    party_size       INTEGER NOT NULL,
    reservation_date DATE NOT NULL,
    start_time       TIME NOT NULL,
    end_time         TIME NOT NULL,
    notes            TEXT,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_reservations_status
        CHECK (status IN ('PENDING', 'CONFIRMED', 'CANCELLED')),
    CONSTRAINT chk_reservations_party_size
        CHECK (party_size BETWEEN 1 AND 20),
    CONSTRAINT chk_reservations_start_time
        CHECK (start_time >= TIME '09:00' AND start_time <= TIME '21:00'),
    CONSTRAINT chk_reservations_end_time
        CHECK (end_time = start_time + INTERVAL '1 hour'),
    CONSTRAINT chk_reservations_not_monday
        CHECK (EXTRACT(DOW FROM reservation_date) <> 1)
);

CREATE INDEX idx_reservations_customer_date
    ON reservations (customer_id, reservation_date DESC, start_time DESC);
CREATE INDEX idx_reservations_status_date
    ON reservations (status, reservation_date ASC, start_time ASC);

CREATE TABLE reservation_tables (
    id               BIGSERIAL PRIMARY KEY,
    reservation_id   BIGINT NOT NULL REFERENCES reservations (id) ON DELETE CASCADE,
    table_id         BIGINT NOT NULL REFERENCES tables (id),
    reservation_date DATE NOT NULL,
    start_time       TIME NOT NULL,
    end_time         TIME NOT NULL,
    is_cancelled     BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT chk_reservation_tables_period
        CHECK (end_time = start_time + INTERVAL '1 hour'),
    CONSTRAINT uq_reservation_tables_reservation_table
        UNIQUE (reservation_id, table_id),
    CONSTRAINT exclude_reservation_tables_overlap
        EXCLUDE USING gist (
            table_id WITH =,
            tstzrange(
                (reservation_date + start_time) AT TIME ZONE 'Africa/Tunis',
                (reservation_date + end_time) AT TIME ZONE 'Africa/Tunis',
                '[)'
            ) WITH &&
        ) WHERE (is_cancelled = FALSE)
);

CREATE INDEX idx_reservation_tables_table_date
    ON reservation_tables (table_id, reservation_date, start_time);
