-- V1 is retained for installations that have already applied it.
-- Stateless JWT no longer stores login sessions or refresh tokens. User accounts remain intact.
DROP TABLE IF EXISTS auth_refresh_token;
DROP TABLE IF EXISTS auth_session;
