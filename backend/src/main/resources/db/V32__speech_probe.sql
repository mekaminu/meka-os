-- Obi's voice (2026-12-17): the deploy report's one Gemini speech check per Google quota day (Pacific), kept across
-- restarts so deploys don't spend the clips Google allows a day. The report's own words only.
CREATE TABLE IF NOT EXISTS speech_probe (
    day   TEXT PRIMARY KEY,
    said  TEXT NOT NULL,
    at_ms BIGINT NOT NULL
);
