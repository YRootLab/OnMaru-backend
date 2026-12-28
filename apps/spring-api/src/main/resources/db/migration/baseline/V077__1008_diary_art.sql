CREATE TABLE onmaru.diary_art (
 job_id uuid NOT NULL REFERENCES onmaru.diary_jobs(id) ON DELETE CASCADE,
 page smallint NOT NULL CHECK(page BETWEEN 1 AND 4),
 mime text NOT NULL CHECK(mime IN ('image/png','image/jpeg')),
 content bytea NOT NULL CHECK(octet_length(content) BETWEEN 1 AND 3145728),
 PRIMARY KEY(job_id,page)
);
