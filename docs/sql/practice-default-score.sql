-- 2026-12-08：每题分值默认1分。请在一个事务中执行，不修改已有分值。
SET LOCAL lock_timeout = '5s';
ALTER TABLE cskg.practice_question ALTER COLUMN score SET DEFAULT 1;
