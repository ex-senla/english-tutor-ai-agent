ALTER TABLE word_info ADD COLUMN next_review_at DATE;
UPDATE word_info SET next_review_at = (CURRENT_TIMESTAMP AT TIME ZONE 'UTC')::date
    + CASE WHEN current_repetitions <= 0 THEN 0
           WHEN current_repetitions = 1 THEN 1
           WHEN current_repetitions = 2 THEN 3
           WHEN current_repetitions = 3 THEN 7
           WHEN current_repetitions = 4 THEN 14
           ELSE 30 END;
ALTER TABLE word_info ALTER COLUMN next_review_at SET NOT NULL;
