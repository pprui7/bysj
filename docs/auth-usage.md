# 师生登录使用说明

> 2026-12-08更新：前端已迁移到根目录 `frontend/` 下的独立Vue项目，原静态页和测试已删除。启动方式见[根目录README](../README.md)，当前认证契约与扩展方式见[前端开发说明](../frontend/README.md)。前端访问 http://localhost:5173/。当前源码的Cookie名为 `refreshToken`，退出需要Bearer Access，CSRF已关闭。**以下是迁移前的历史说明，不描述当前实现。**

## 当前版本（2026-12-08：HttpOnly Cookie + CSRF）

以 `auth/` 模块代码为准。用户已确认 Refresh Token 使用 HttpOnly Cookie，并启用 CSRF 防护。本节替代此前双令牌同时由前端保存的描述；更早 `/api/auth` 设计保留为历史资料。

前端是 Spring Boot 同源托管的 HTML/CSS/JavaScript，应用启动后访问 http://localhost:8000/，无需单独启动前端服务。修改 Java 代码后需重启应用，再 Ctrl+F5 刷新页面。页面支持登录、师生身份、个人信息、刷新状态、刷新页面恢复登录及退出。

## 令牌与 Cookie

- Access Token：登录/刷新响应的 `data.accessToken`，仅保存在页面内存，不写入 localStorage、sessionStorage 或 Cookie。查询用户信息时通过 `Authorization: Bearer ...` 发送。
- Refresh Token：只通过 `Set-Cookie` 下发，名称 `refresh_token`，`HttpOnly`、`SameSite=Lax`、`Path=/auth`、有效期7天，不设置 Domain。不会出现在 JSON 响应中，JavaScript 无法读取。浏览器在刷新和退出请求中自动携带它。
- 刷新成功后同时更新 Access Token 和 Refresh Cookie，Cookie 有效期重新计算7天。刷新失败不写 Refresh Cookie，避免并发失败响应覆盖已成功轮换的 Cookie。
- Refresh JWT 包含随机 `jti`，保证同一秒内刷新也产生不同的令牌；Redis仍通过Lua原子比较并替换令牌。
- 退出成功后删除后端会话、清除 Refresh Cookie 和 CSRF Cookie，并清空内存 Access Token。Redis 故障时保留 Cookie 供重试；已经过期/无效的 Refresh Cookie 可清除。
- 页面启动时尝试通过 Refresh Cookie 恢复登录；无有效 Cookie 时显示登录表单。

## CSRF 防护

所有非安全方法（包括登录、刷新、退出 POST）均由 Spring Security CSRF 过滤器校验，不因携带 Bearer Token 而跳过。

前端每次 POST 前先请求 `GET /auth/csrf`，取得 `data.headerName` 与 `data.token`，然后通过该请求头发送 token。Cookie 与请求头缺失或不匹配时返回 HTTP 403 和统一 `R`，业务操作不会执行。

CSRF Cookie 名为 `XSRF-TOKEN`，也设置 HttpOnly、SameSite=Lax、Path=/；页面通过 CSRF 接口获取请求头所需的 token，不读取 Cookie。使用 CookieCsrfTokenRepository，不创建 HttpSession。保留默认的 XOR token 处理。登录和退出后清除旧 CSRF Cookie；前端下次 POST 重新获取。

支持 Web Locks 的浏览器会把“获取 CSRF + 认证 POST”放在同一个同源锁内，串行协调多标签页操作。不支持 Web Locks 时，后端仍执行 CSRF 与 Redis 原子校验，但同时操作多个标签页可能需要重新登录。

## 统一 R 响应与接口

成功 `code` 是字符串 `200`，错误使用对应字符串 HTTP 状态码，并返回对应 HTTP 状态。

登录、刷新成功：

```json
{"code":"200","message":"操作成功","data":{"accessToken":"..."}}
```

CSRF 校验失败（HTTP 403）：

```json
{"code":"403","message":"请求校验失败，请重新获取CSRF令牌","data":null}
```

| 方法与路径 | 请求 | 成功 data |
| --- | --- | --- |
| GET /auth/csrf | 无 | headerName、token |
| POST /auth/login | CSRF Cookie/头；JSON username、password | accessToken；Refresh Token 通过 Cookie 下发 |
| POST /auth/refresh | CSRF Cookie/头；refresh_token Cookie；无需请求体 | accessToken；更新 Refresh Cookie |
| GET /auth/info | Authorization: Bearer accessToken | id、username、realName、role，不含密码哈希 |
| POST /auth/logout | CSRF Cookie/头；refresh_token Cookie；无需请求体 | null；清除 Cookie |

刷新接口不再接受请求体中的 refreshToken 作为认证凭证；缺少 Refresh Cookie 返回401。退出没有 Refresh Cookie 时为幂等成功，但仍必须通过 CSRF 校验。请求不附带过期的 Access Token，以免它阻止刷新流程。

```javascript
async function authPost(path, body) {
  const csrfResponse = await fetch('/auth/csrf', { credentials: 'same-origin', cache: 'no-store' });
  if (!csrfResponse.ok) throw new Error('无法获取 CSRF Token');
  const csrf = (await csrfResponse.json()).data;
  const response = await fetch(`/auth/${path}`, {
    method: 'POST',
    credentials: 'same-origin',
    headers: { 'Content-Type': 'application/json', [csrf.headerName]: csrf.token },
    ...(body === undefined ? {} : { body: JSON.stringify(body) })
  });
  const result = await response.json();
  if (!response.ok || result.code !== '200') throw new Error(result.message);
  return result.data;
}
```

## 启动与环境

需要 Java 21、PostgreSQL、Redis。数据库及 Redis 连接信息位于 `auth/src/main/resources/application.properties`。JWT 使用 `auth.jwt.secret`、`auth.jwt.issuer`、`auth.jwt.audience`；签名秘密应为至少32字节的Base64值。

本地现有服务采用 HTTP，因此该配置文件将 `auth.cookie-secure` 默认设置为 false。HTTPS 部署必须设置 `AUTH_COOKIE_SECURE=true`，Refresh 和 CSRF Cookie 都会带 Secure；代码层缺省值仍为 true。HttpOnly 在两种环境中始终开启。

```powershell
$env:JAVA_HOME = 'C:/Users/10522/.jdks/jdk-21.0.12+8'
$env:PATH = "$env:JAVA_HOME/bin;$env:PATH"
mvn -f auth/pom.xml package
java -jar auth/target/auth-0.0.1-SNAPSHOT.jar
```

本机已有手动测试账号及操作步骤见 `docs/login-manual-test.md`。本轮不修改这些账号，不自动操作用户正在运行的业务服务。

## 隔离测试

```powershell
mvn -f auth/pom.xml test
node --test auth/src/test/js/login.test.cjs
```

Java 测试使用独立 H2、测试密钥和 Redis/UserService mock，不连接业务 PostgreSQL/Redis。使用真实 Security 过滤链和 CSRF 接口生成 Cookie/请求头，验证保护、Cookie属性、JSON不泄露刷新凭证、清除及失败行为；真实JWT编码/解码验证签发和随机jti。

JavaScript 测试执行实际脚本，在DOM和HTTP边界使用替身，验证自动恢复、每次POST获取CSRF、凭证自动携带、无refresh请求体、401/403/503处理及重复提交保护。真实应用由用户重启后手动验证。
