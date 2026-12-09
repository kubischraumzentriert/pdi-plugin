-- State table for the standard-step content-hash example.
-- Each distinct relevant row content is forwarded once per STATE_DB file.
CREATE TABLE IF NOT EXISTS processed_content (
    content_sha256 TEXT PRIMARY KEY NOT NULL CHECK (length(content_sha256) = 64),
    fingerprint_scope TEXT NOT NULL,
    aufnr TEXT NOT NULL,
    gstrp TEXT NOT NULL,
    pgmng REAL,
    wemng REAL,
    pamng REAL,
    optional_note TEXT,
    processed_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
);

