-- Placeholder so Flyway has a first version. btree_gist is installed by
-- docker/postgres/init (superuser). App tables start in later versions.

CREATE TABLE app_meta (
    key TEXT PRIMARY KEY,
    value TEXT NOT NULL
);

INSERT INTO app_meta (key, value) VALUES ('purpose', 'coffee_manager');
