> 历史计划：2026-12-07后续用户要求引入Redis，refresh每次轮换并滑动续期。当前方案以docs/auth-jwt-design.md为准。

# Stateless JWT simplification

User authorized replacing server-side token state with stateless access and refresh JWTs and reducing the number of classes.

- [x] Replace tests for session revocation with stateless contracts: access returned as R<String>, refresh JWT in HttpOnly cookie, reusable refresh, no database authentication lookup, logout/password change do not revoke existing tokens.
- [x] Consolidate authentication into AuthController, AuthService, JwtService, SecurityConfig, User, Role and UserRepository. Keep only validated request records nested in the controller; no token/user response wrappers.
- [x] Keep common R and exception handling. JWT validates fixed HS256, issuer, audience, subject, roles, dates, jti and separate access/refresh purpose. Refresh lifetime is fixed at seven days, not extended by refresh requests.
- [x] Preserve existing Flyway V1 checksum and add V2 to remove the two obsolete token tables without deleting sys_user data.
- [x] Test wrong token type, tampering, expiry, CSRF and role boundaries; verify database migration and stateless behavior after password changes and account changes.
- [x] Review the new implementation, clean-package, update usage/design/memory and report the non-revocation behavior clearly.

No Redis, HttpSession, token blacklist, token version or token/session persistence. Normal protected requests and refresh do not access user records. Local CSV import remains removed. Database connection remains directly configured in application.properties.

User steering: finish code changes first, then run tests together; no per-change red/green execution is required.
