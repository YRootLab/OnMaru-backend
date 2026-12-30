-- Public catalog translation cache, separate from authoritative source records.
SET LOCAL lock_timeout = '5s';
SET LOCAL statement_timeout = '30s';
CREATE TABLE onmaru.public_content_translations (
    source_hash char(64) NOT NULL,
    locale varchar(12) NOT NULL,
    translated_text text NOT NULL CHECK (length(translated_text) BETWEEN 1 AND 6000),
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (source_hash, locale),
    CHECK (locale = 'en')
);
COMMENT ON TABLE onmaru.public_content_translations IS
    'Machine translations of public catalog text; immutable source hash includes prompt version, never a source of place facts';

