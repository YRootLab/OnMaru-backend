SET LOCAL lock_timeout = '5s';
ALTER TABLE onmaru.public_content_translations
    DROP CONSTRAINT public_content_translations_locale_check,
    ADD CONSTRAINT public_content_translations_locale_check CHECK (locale IN ('en', 'ja', 'zh'));
