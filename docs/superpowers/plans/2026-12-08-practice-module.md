# 练习模块分阶段实施计划

**依据：** 本聊天中用户确认的四表方案；全部单选题，不设人工评分；不需要 sort 字段；增加按 ID 查题目；每完成一个 Controller 停止；全部代码完成后统一测试。

**架构：** auth 仍为启动应用，加载普通 JAR practice。common 提供 R、错误码、业务异常、全局HTTP异常处理和JSON响应写入；安全过滤器留在 auth。practice 用 MyBatis-Plus 完成单表访问，后续用 MyBatis XML 实现排名和联表。2026-12-08按用户后续要求删除auth原common包，将剩余两类迁入根common模块并显式注册。

**约束：** Java 21，Spring Boot 4.2.0，PostgreSQL cskg schema，MyBatis-Plus Boot 4 starter 3.5.19。依赖版本由根 POM 管理。保留已有数据、连接配置与前端。不创建新测试套件或执行测试，统一测试安排在后续代码完成后。

## 阶段一：表与 ExerciseController（本轮截止点）

- [x] `docs/sql/practice-schema.sql`：新增 practice、practice_question、practice_submission、practice_answer；无排序字段；不保存题目快照，仅关联exercise；总分和逐题分数为 numeric；唯一约束防止重复题目与重复提交；外键保护现有数据。
- [x] 在当前已授权数据库中执行建表事务，只确认结构，不进行接口或业务测试。
- [x] 根 POM 注册 common、practice，统一管理内部模块和 MyBatis-Plus starter/分页依赖。
- [x] common 提取 `R`、`BusinessException`、`ErrorCode`；auth 修改引用并保留认证适配逻辑，加载 practice 配置。
- [x] practice 新增 `Exercise`、`ExerciseMapper`、`ExerciseService`、`ExerciseView`、`PracticeModuleConfiguration`、`ExerciseController`。按用户后续要求删除 PageResult，直接返回 MyBatis-Plus Page。
- [x] 实现 `GET /api/exercises?chapterNo=&page=1&size=20` 和 `GET /api/exercises/{id}`。按2026-12-08用户最新确认，教师返回答案，学生可通过includeAnswer=true获取答案；不返回来源原文。题目不存在返回R/404，参数错误返回R/400；列表按章节、题号、ID稳定排序，但不存sort字段。
- [x] 保存接口说明与项目记忆；静态检查修改，然后停止，不进入第二个 Controller。

## 阶段二：PracticeController（本轮截止点）

- [x] 发布 `POST /api/practices`：教师身份来自安全上下文，按章选择全部题目，缺答案/选项或非单选则拒绝并列出问题，不跳过。事务保存练习和题目关联，题数及满分由后端计算。
- [x] 查询 `GET /api/practices`、`GET /api/practices/{id}`：直接返回Page列表，学生练习详情排除标准答案，返回本人提交状态。习题接口允许学生主动取答案的最新要求保留。
- [x] 发布采用命名TransactionTemplate，内部JdbcTransactionManager使用MyBatis对应DataSource，REPEATABLE_READ/30秒；不注册第二个PlatformTransactionManager Bean，避免JPA自动配置退让。
- [x] 配置Short[]与PostgreSQL数组映射，XML分页联表、当前题目联表查询及批量题目关联插入；静态检查后停止，不运行测试。

## 阶段三：SubmissionController（代码已写入，本轮停止）

- [x] 提交 `POST /api/practices/{id}/submissions`：每学生每练习一次，校验题目归属/重复/选项/截止时间，按提交时题库标准答案判分，未答零分，汇总与明细同事务。
- [x] `GET /api/practices/{id}/submissions/me`：本人结果；教师列表及指定提交详情仅允许发布教师访问。
- [x] `GET /api/practices/{id}/rankings`：XML SQL 用 RANK 按分数排名，全局排名后分页，同分并列，时间和ID仅稳定展示。
- [x] 按用户最新要求，重复提交统一返回409“已提交该练习，请勿重复提交”，不比较答案；不接受客户端分数或用户ID。
- [x] 完成后停止。

## 统一测试阶段（全部代码完成后）

- 分值覆盖验证：questionScores省略/null/空列表默认全1分；只传部分题时其余1分；重复/范围外ID、空项、空分值、零负数、超精度返回400；总分等于持久化逐题分值之和。
- Java 21 根工程编译/打包，验证依赖、Spring 扫描和 JPA/MyBatis 共存。
- 隔离PostgreSQL验证章节/ID查询、习题includeAnswer最新策略、练习详情角色字段策略、400/401/403/404、分页边界。
- 发布验证全部题目、题目集合固定、内容随题库修改变化、无效题拒绝、异常事务回滚。
- 提交验证自动判分、漏答、越权、重复题、截止、并发重复提交和原始答案持久化。
- 排名验证并列名次与跨页名次，教师查询资源权限。
- 不把静态审查或建表结构确认记录为测试通过。

## 2026-12-08 最新变更：取消快照

用户明确不需要练习快照。已删除ExerciseSnapshot、序列化逻辑及数据库question_snapshot列，保留四表结构和关联外键。新建表脚本与现有库迁移均已同步。后续评分读取当前exercise答案，既有提交分数不自动重算；测试仍统一延后。

2026-12-08：SubmissionController及配套DTO、实体、Mapper/XML、Service代码已写入；仅静态检查，统一测试尚未执行。并发唯一键冲突在事务回滚后新事务读取胜者结果，教师详情使用currentCorrectAnswer明确当前题库答案。
