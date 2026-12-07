# 师生登录使用说明

## 登录验证页面

启动应用后访问 `http://localhost:8080/`（以实际服务端口为准）。页面是Spring Boot托管的原生HTML/CSS/JavaScript，无需Node、npm或独立前端服务；不要用 `file://` 直接打开HTML。

页面支持账号密码登录、密码显示切换、当前用户及师生角色展示、验证当前用户、刷新登录状态和退出。刷新浏览器会尝试恢复登录；未登录时回到登录表单。错误密码、连接失败和服务错误均有提示。验证记录仅保留本次页面访问的最近4条操作，不显示密码或令牌。

请使用数据库中已存在且启用的账号。生产应用没有默认账号，测试用的虚构账号不会写入业务数据库。HTTP本地运行时设置 `AUTH_COOKIE_SECURE=false`；否则Cookie可能无法按预期工作。PostgreSQL、Redis和JWT配置见下文。

access仅保存在JavaScript内存中，不写入localStorage/sessionStorage；refresh由HttpOnly Cookie管理。每次POST前重新获取CSRF。页面内刷新请求合并，支持Web Locks的浏览器会串行处理同源多标签页的认证POST；不支持该API的浏览器请避免多标签页同时刷新。

2026-12-07验证：23项Maven测试通过且package成功。使用隔离H2、独立Redis和虚构师生账号完成浏览器验证：错误密码提示、学生登录、教师登录、获取当前用户、刷新登录、重载恢复、退出及退出后重载；检查390px窄屏无横向溢出。未连接业务PostgreSQL/Redis。

## 环境与数据库

使用Java 21、Maven、PostgreSQL和Redis。数据库连接直接在`src/main/resources/application.properties`中填写：

```properties
spring.datasource.url=jdbc:postgresql://localhost:5432/bysj
spring.datasource.username=postgres
spring.datasource.password=YOUR_DATABASE_PASSWORD

spring.data.redis.host=localhost
spring.data.redis.port=6379
spring.data.redis.password=
spring.data.redis.database=0
spring.data.redis.timeout=2s
spring.data.redis.connect-timeout=2s
```

Redis连接信息也由你填写；本地无密码可保留空值，启动应用前启动Redis。Redis丢失有效令牌状态后需重新登录；部署时使用适当的持久化及访问控制。

本机默认java此前为19，可在PowerShell中切换：

```powershell
$env:JAVA_HOME = 'C:/Users/10522/.jdks/jdk-21.0.12+8'
$env:PATH = "$env:JAVA_HOME/bin;$env:PATH"
```

生成至少32字节的JWT签名秘密，保留它供重启使用，不提交到Git：

```powershell
$jwtKeyBytes = New-Object byte[] 32
[System.Security.Cryptography.RandomNumberGenerator]::Fill($jwtKeyBytes)
$env:JWT_SECRET = [Convert]::ToBase64String($jwtKeyBytes)
# 仅HTTP本地开发设置false；HTTPS部署保持默认true。
$env:AUTH_COOKIE_SECURE = 'false'
$env:REDIS_SERVER = 'D:/Redis-x64-5.0.14.1/redis-server.exe' # 测试依赖，可按机器修改
mvn clean package
java -jar target/bysj-0.0.1-SNAPSHOT.jar
```

JWT秘密为空、不是Base64或解码后不足32字节会导致启动失败。用户密码存BCrypt哈希，不能把明文直接填入password_hash。项目没有默认账号、本地CSV导入或公开注册接口。

Flyway自动迁移：V1保持原样，V2删除原来的会话和刷新令牌表，保留sys_user。升级后原格式令牌需要重新登录。Hibernate只验证结构。

## 登录和刷新直接返回字符串

统一响应R仍然保留。登录或刷新成功：

```json
{"code":"SUCCESS","message":"操作成功","data":"eyJ..."}
```

`data`就是access JWT，不再有`data.accessToken`等响应对象。refresh JWT通过HttpOnly Cookie下发，JavaScript不需要也不能读取该Cookie。

| 方法和路径 | 请求 | 返回data |
| --- | --- | --- |
| GET /api/auth/csrf | 无 | headerName、token |
| POST /api/auth/login | username、password | access字符串 |
| POST /api/auth/refresh | refresh_token Cookie | 新access字符串；新refresh通过Cookie下发 |
| GET /api/auth/me | Bearer access | id、username、realName、role |
| POST /api/auth/logout | CSRF Cookie和头 | null |
| POST /api/auth/change-password | Bearer access；oldPassword、newPassword | null |

所有认证POST都需要CSRF Cookie和对应请求头。无效参数400，认证失败401，角色权限/CSRF失败403，Redis连接失败/超时503，其他内部错误500，失败也返回R。登录和改密请求不接受额外字段，例如role或目标userId。

## 前端最小调用方式

建议前后端同源，开发环境通过代理请求/api。access放前端内存，refresh留在浏览器Cookie中。

```javascript
let access = null;
let csrf = null;

async function loadCsrf() {
  const response = await fetch('/api/auth/csrf', { credentials: 'same-origin' });
  const body = await response.json();
  if (!response.ok) throw new Error(body.message);
  csrf = body.data;
}

async function login(username, password) {
  await loadCsrf();
  const response = await fetch('/api/auth/login', {
    method: 'POST', credentials: 'same-origin',
    headers: { 'Content-Type': 'application/json', [csrf.headerName]: csrf.token },
    body: JSON.stringify({ username, password })
  });
  const body = await response.json();
  if (!response.ok) throw new Error(body.message);
  access = body.data;
  await loadCsrf(); // 登录成功清除了旧CSRF Cookie。
}

async function me() {
  const response = await fetch('/api/auth/me', {
    headers: { Authorization: `Bearer ${access}` }
  });
  const body = await response.json();
  if (!response.ok) throw new Error(body.message);
  return body.data;
}

let refreshPending = null;
function refresh() {
  // 同一页面只发一次刷新，并发业务请求共用此Promise。
  if (refreshPending) return refreshPending;
  refreshPending = (async () => {
    await loadCsrf();
    const response = await fetch('/api/auth/refresh', {
      method: 'POST', credentials: 'same-origin',
      headers: { [csrf.headerName]: csrf.token }
    });
    const body = await response.json();
    if (!response.ok) {
      if (response.status === 401) access = null;
      throw new Error(body.message);
    }
    access = body.data;
  })().finally(() => { refreshPending = null; });
  return refreshPending;
}
```

刷新页面后可以调用refresh恢复access。刷新请求无需Authorization。不要对403/500/503盲目刷新；401时重新登录，503提示稍后重试。多个标签页还需要协调刷新（例如Web Locks），避免同一旧refresh被同时使用。登录、退出、改密后下次POST前重新获取CSRF；普通Bearer请求和刷新不清除CSRF。

## JWT与Redis的分工

access默认15分钟，refresh默认7天，由`auth.jwt.access-ttl`与`auth.jwt.refresh-ttl`配置。每次刷新同时签发新access和新refresh；新refresh的到期时间从本次刷新重新计算为7天，Cookie Max-Age和Redis TTL同步更新。持续刷新可以持续续期，本版没有绝对登录时长上限。access和refresh不能互换用途。

access鉴权只验证JWT，不查数据库或Redis，也不使用HttpSession。refresh是有状态的：Redis每次登录保存一个`bysj:auth:refresh:<sid>`键，值为当前有效的jti，不保存JWT原文。Lua原子比较并替换jti；旧refresh立即失效，同一旧令牌并发刷新只有一次成功。失效/过期返回401，失败响应不设置Cookie，避免覆盖并发成功响应的新Cookie。

退出会删除当前登录的Redis键，清除refresh和CSRF Cookie；前端同时清除内存access。改密成功时也撤销请求Cookie对应的当前登录，其他设备不受影响；未携带refresh Cookie的改密无法定位登录记录，因此只改密码。Redis撤销失败会回滚密码修改。Redis和数据库不构成分布式事务：若撤销后数据库提交失败，可能需重新登录，但旧密码不会静默被修改。

已有access在退出、改密后仍可使用到自身过期。角色、禁用/删除状态不会自动同步到已有JWT；刷新也不查询用户表，持续续期会保留原身份快照。若运维需要禁止某个已有登录继续刷新，可删除其Redis键。这里未实现用户全设备撤销或禁用联动接口。

Redis不可用时，登录、刷新及需要撤销的退出/改密请求返回503，绝不降级成可重复刷新的无状态refresh；已有access鉴权不受影响。刷新成功但响应丢失时，旧令牌已失效，需重新登录。

角色来自签名后的JWT，/api/student/**要求STUDENT，/api/teacher/**要求TEACHER。/me返回的是登录时的信息快照，不查询用户表。后续课程、作业等业务仍需检查数据归属。

为保持精简，本版本不内置登录限流状态；生产可在反向代理配置登录频率限制。登录验证页面见本文开头。

## 测试

```powershell
# 测试会自动启动独立Redis进程，随机端口，不使用业务Redis。
# 如redis-server不在PATH，指定可执行文件：
$env:REDIS_SERVER = 'D:/Redis-x64-5.0.14.1/redis-server.exe'
mvn test
```

默认使用内存H2和临时Redis，不连接你填写的业务数据库或Redis。Redis测试关闭持久化，测试JVM退出时停止进程。覆盖轮换、滑动过期、并发唯一成功、重放拒绝、退出撤销、Redis故障及改密回滚。另有迁移测试验证V2删除旧令牌表而保留用户数据。测试JWT密钥只在测试资源中，不打包到应用。
