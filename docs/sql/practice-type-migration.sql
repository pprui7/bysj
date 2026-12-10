-- Run once on an existing practice table. The column name follows the current database spelling.
ALTER TABLE cskg.practice ADD COLUMN IF NOT EXISTS pratice_type integer;
UPDATE cskg.practice p SET pratice_type = CASE WHEN u.role = 'STUDENT' THEN 0 ELSE 1 END
FROM cskg.users u WHERE u.id = p.publisher_id;
ALTER TABLE cskg.practice ALTER COLUMN pratice_type SET DEFAULT 1;
ALTER TABLE cskg.practice ALTER COLUMN pratice_type SET NOT NULL;
DO $$ BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint
                   WHERE conrelid = 'cskg.practice'::regclass AND conname = 'ck_practice_type') THEN
        ALTER TABLE cskg.practice ADD CONSTRAINT ck_practice_type CHECK (pratice_type IN (0, 1));
    END IF;
END $$;
