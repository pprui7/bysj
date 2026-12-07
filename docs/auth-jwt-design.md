# JWT与Redis认证方案

状态：2026-12-07用户要求引入Redis，并明确同时采用refresh轮换和滑动过期。access保持无状态，refresh在Redis保存有效状态；本阶段只实现后端。

## 结构

`common`保留统一响应`R<T>`、错误码和异常处理。`auth`只保留七个主要类：

| 类 | 职责 |
| --- | --- |
| AuthController | 登录、刷新、退出、改密、当前用户接口；设置/清除Cookie |
| AuthService | 访问用户表，校验账号密码、修改密码 |
| JwtService | 签发与校验JWT，Redis登记/原子轮换/撤销refresh |
| SecurityConfig | BCrypt、安全过滤链、角色授权、CSRF和401/403响应 |
| User | 用户表实体 |
| Role | STUDENT/TEACHER角色枚举 |
| UserRepository | 用户表访问 |

登录和改密参数是控制器内的两个record，仅用于参数校验。没有TokenResponse、UserResponse、自定义Principal、会话实体、刷新令牌仓储、令牌清理任务或独立配置包装类。

## 双JWT规则

- access有效期15分钟，通过Authorization: Bearer发送。
- refresh有效期7天，放在HttpOnly Cookie中。
- 两种JWT均采用固定HS256，验证签名、issuer、audience、sub、iat、exp、jti、角色及token_use。
- token_use明确区分access和refresh；refresh不能访问业务接口，access不能用于刷新。
- JWT携带用户ID、账号、姓名和角色，不携带密码等秘密。
- 每次刷新返回新access，并通过Cookie签发新refresh；refresh的exp重新设为当前时间+7天，access为当前时间+15分钟。没有绝对登录时长上限。
- 每个登录拥有独立UUID sid，refresh携带sid；Redis键bysj:auth:refresh:<sid>保存当前jti及到期TTL，不保存JWT原文。
- Lua原子比较旧jti并替换为新jti、更新TTL；旧令牌立即失效，并发刷新仅一次成功。键不存在、已过期或jti不匹配均拒绝。
- 只记录当前有效jti，无需永久保存失效令牌。没有HttpSession、数据库会话表或令牌表。
- 普通鉴权、当前用户和刷新接口不查询用户表；用户表仅用于登录校验和修改密码。

## 行为边界

退出删除当前sid对应Redis键，连同已轮换的后继refresh一起撤销；其他登录不受影响。改密在数据库事务内撤销请求Cookie对应的登录，Redis失败回滚密码变更；没有Cookie则只修改密码。Redis和数据库之间不使用分布式事务。

access仍无状态，退出/改密不撤销已有access。刷新与/me不查询用户表，已有JWT角色、禁用状态不自动同步。持续滑动续期可能长期保留身份快照；用户全设备撤销、禁用联动不在本次范围。

刷新失败不清空Cookie，防止并发失败响应覆盖成功Cookie；前端合并并发刷新，多标签页另行协调。Redis不可用不签发/接受refresh，已有access仍可访问业务接口。刷新提交后响应丢失需重新登录。Redis状态丢失需重新登录。

## 接口

| 路径 | 返回 |
| --- | --- |
| POST /api/auth/login | R<String>，data为access JWT；refresh通过Cookie下发 |
| POST /api/auth/refresh | R<String>，data为新access JWT；Cookie写入新refresh |
| GET /api/auth/me | R<Map<String,Object>>，来自JWT的id/username/realName/role |
| POST /api/auth/logout | R<Void>，撤销当前登录refresh并清除Cookie |
| POST /api/auth/change-password | R<Void>，验证旧密码后更新哈希 |
| GET /api/auth/csrf | R<Map<String,String>>，headerName/token |

保留真实HTTP状态码：参数错误400、认证失败401、权限不足或CSRF失败403、Redis连接失败/超时503、其他服务异常500。Cookie相关POST受CSRF保护；CSRF使用双提交Cookie，不创建服务端会话。普通Bearer认证不重置CSRF，登录、退出、改密成功时清除旧CSRF Cookie。

## 数据库与兼容

数据库与Redis信息在application.properties中直接填写，保留用户指定的预设项。仅sys_user是当前认证需要的业务表。

Flyway V1保留原校验和；V2删除旧auth_refresh_token与auth_session表，保留所有用户数据。升级后旧格式令牌无法通过新声明校验，需要重新登录。不要手动修改已经执行的V1。

本地CSV导入已移除，不新增账号导入或公开注册接口。登录账号须已存在于用户表。

## 验证范围

统一完成代码修改后运行测试：字符串响应、双JWT类型隔离、过期/伪造拒绝、角色权限、CSRF、无数据库依赖、Redis原子轮换/滑动期限/并发重放/故障关闭、退出撤销/改密回滚、V1到V2升级的数据保留。测试启动隔离Redis进程，不接触业务实例。最新运行结果记录在PROJECT_MEMORY.md。
