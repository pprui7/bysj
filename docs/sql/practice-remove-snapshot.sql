-- 2026-12-08 用户确认移除练习快照。请在一个事务中执行。
-- 仅删除快照列，保留题目关联、分值、提交和作答记录；不修改exercise。
SET LOCAL lock_timeout = '5s';
ALTER TABLE cskg.practice_question DROP COLUMN IF EXISTS question_snapshot;
COMMENT ON TABLE cskg.practice_question IS '已发布练习的题目关联和分值；题目内容读取exercise当前数据，无快照或排序字段';
