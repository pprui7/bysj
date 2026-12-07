-- Local manual-login test data. Password for both accounts: Test123456!
-- Run against the configured postgres database. Existing accounts are not modified.
BEGIN;
INSERT INTO cskg.users (username, password, real_name, role)
SELECT 'student01', '$2a$10$LyRLltCF9EgpVulKHEnEvORFa1CUkgZwIzqQz5FcIYhgIO0Jk6hQO', '测试学生', 'STUDENT'
WHERE NOT EXISTS (SELECT 1 FROM cskg.users WHERE username = 'student01');
INSERT INTO cskg.users (username, password, real_name, role)
SELECT 'teacher01', '$2a$10$LyRLltCF9EgpVulKHEnEvORFa1CUkgZwIzqQz5FcIYhgIO0Jk6hQO', '测试教师', 'TEACHER'
WHERE NOT EXISTS (SELECT 1 FROM cskg.users WHERE username = 'teacher01');
COMMIT;
