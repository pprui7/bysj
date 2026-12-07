# 本机手动测试登录

本次 Cookie/CSRF 代码更新后，先重启后端，再按 Ctrl+F5 刷新页面。浏览器直接打开 **http://localhost:8000/**。前端是 Spring Boot 托管的 HTML/CSS/JavaScript，与后端共用 8000 端口，无需 npm、Node 开发服务器或额外启动命令。

如页面仍显示旧内容，按 Ctrl+F5 强制刷新。请使用 8000 端口；先前 8765 端口仅用于静态布局预览。

## 已加入本机真实数据库的测试账号

| 身份 | 账号 | 密码 |
| --- | --- | --- |
| 学生 | student01 | Test123456! |
| 教师 | teacher01 | Test123456! |

数据位于 `postgres` 数据库的 `cskg.users` 表，密码以 BCrypt 哈希保存。应用本身不会自动创建这些测试账号。

初始化脚本：`docs/sql/login-demo-data.sql`。脚本仅在账号不存在时插入，不修改已有账号的密码或身份，可在数据库工具中手动执行。

## 手动操作

1. 输入上面的学生或教师账号，点击“登录平台”。
2. 登录后检查姓名、账号、身份；可点击“更新个人信息”。
3. 点击“刷新登录状态”，检查操作提示。
4. 点击“退出登录”，返回登录表单。
5. 可自行尝试错误密码、空字段和两种身份。

Access Token 只保存在页面内存；Refresh Token 由 HttpOnly Cookie 保存。刷新浏览器后会自动尝试恢复登录；点击“退出登录”会清除 Cookie。

当前前端对接 `/auth/csrf`、`/auth/login`、`/auth/info`、`/auth/refresh`、`/auth/logout`，均按 `R` 的 `code/message/data` 解析，成功 code 为字符串 `200`。

## 查看 HttpOnly Cookie 和 CSRF

- 登录后，在浏览器开发者工具的 Application / Cookies 中查看 `refresh_token`：HttpOnly 应勾选，Path 为 `/auth`，SameSite 为 Lax。`document.cookie` 无法读取它。
- Network 中登录/刷新响应的 JSON 只包含 `data.accessToken`，没有 `refreshToken`；Cookie 通过响应头 Set-Cookie 设置。
- 每次提交前会请求 `/auth/csrf`，随后 POST 请求中包含 `X-XSRF-TOKEN` 请求头。去掉该头或故意改错后重放 POST，应得到403。
- 刷新页面应恢复登录；退出后再次刷新页面，应停留在登录表单。
- 本地 HTTP 配置使用 `auth.cookie-secure=false`；部署到 HTTPS 时设置 `AUTH_COOKIE_SECURE=true`。
