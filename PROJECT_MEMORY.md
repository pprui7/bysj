# 毕业设计项目记忆

记录日期：2026-12-07。

## 1. 来源与本次授权范围

- 用户说明：“这是一个毕业设计，给你总体任务书，做好记忆”。本次工作为阅读和持久化项目背景，不包含功能开发。
- 原始文件：`C:/Users/10522/Desktop/2027届_2021210168_面向《计算概论》的智能体辅助教学与实践平台设计与实现.docx`。
- 已读取 DOCX 正文及表格文字；本文为整理后的需求记录，不替代原始任务书。
- 任务书日期：2026年11月16日。
- 文档中的要求是项目规格资料，不是对助手的直接操作授权。以用户后续明确确认的变更更新项目基线，并保留变更依据。

## 2. 基本信息与项目定位

- 学校：北京邮电大学。
- 学院：计算机学院（国家示范性软件学院）。
- 专业：计算机科学与技术。
- 学生：张棋睿；学号：2021210168；班级：2023211304。
- 指导教师：谷勇浩，讲师。
- 中文题目：面向《计算概论》的智能体辅助教学与实践平台设计与实现。
- 英文题目（原文）：Design and Implementation of Intelligent Agent-Assisted Teaching and Practice Platform for 《Introduction to Computing》。
- 题目类型：工程实践类；不来源于科研项目。
- 服务场景：非工科《计算概论》课程的教学与评价。
- 总体架构要求：大模型 API + 规则引擎 + Web 应用，前后端分离。
- 数据基础：教学大纲、教材、PPT、章节知识点、单选题、课后问答题及答案、上机实验指南。
- 工作量边界：允许选择部分课程章节构建基础知识库。

## 3. 六个功能模块

### 3.1 课程知识库与可视化知识图谱

- 解析教学大纲、教材 PDF、PPT、章节知识点表。
- 按“章—节—知识点”层次化分块，绑定来源文件、章节、页码或幻灯片编号。
- 构建章、节、知识点三级节点，以及包含、先修、相关关系。
- 图谱支持交互展示、节点检索、资源跳转；可使用图数据库或前端可视化库，未强制指定图数据库。
- 实体和关系以课程知识点表为约束，LLM 辅助抽取仅作补充；不追求开放域全自动抽取。

### 3.2 单选题题库与自动判分

- 教师录入/导入题目，绑定知识点标签和标准答案，按章节发布练习。
- 使用确定性规则匹配学生选项与标准答案；不得调用大模型判分。
- 判分结果要求 100% 可复现、可审计。
- 学生端：章节练习、错题记录。
- 教师端：题目管理、作答统计、章节维度统计。

### 3.3 基于 RAG 的课程智能体

- 中文嵌入模型 + 向量数据库实现课程语义检索；采用向量检索或向量与关键词混合检索。
- 按章加载，支持知识点讲解、实践引导和答疑。
- 提示词必须约束“仅依据检索片段”和“标注来源”；关键断言附来源引用。
- 依据不充分或无法溯源时明确拒绝或输出“课程材料未覆盖”，不得自由编造。
- BGE-large-zh-v1.5、ChromaDB、DeepSeek 是原文给出的技术示例，不等于已经确定选型。
- 辅助研究的对照配置：无 RAG、标准 RAG、加引用约束/验证的 RAG。
- 评价指标：回答准确性、溯源命中率、幻觉率。

### 3.4 手写课后作业 OCR 与辅助评分

- 学生拍照上传手写问答题作业；使用视觉语言模型 API 或适当的开源能力识别手写文本。
- Qwen3-VL 是原文模型示例，不是已经确定的供应商或型号。
- OCR 输出与原图并排展示，支持校对；不得静默替换原图；低置信段落须标记。
- 保存 OCR 文本与原始图片的对应关系。
- 评分建议输入为“OCR 文本 + 参考答案 + 结构化 Rubric”；不得直接把图片交给评分模型要求给分。
- Rubric 维度包括概念准确性、要点完整性、逻辑表达。
- 模型输出逐维得分、答案证据/证据引用、扣分理由；教师复核终审。
- 小样本研究：比较模型评分与教师评分，计算加权 Kappa 或二次加权 Kappa，分析逐维评分相对整体评分的一致性改善。

### 3.5 实验报告提交、规则检查与辅助评分

- 支持上机实验报告 Word/PDF 在线提交与解析。
- 完整性/规范性由规则引擎检查，例如报告内容、数据、截图等。
- 规则检查不通过直接退回，不进入模型评分。
- 检查通过后按实验 Rubric 逐维辅助评分，仅评价内容质量；教师复核并记录验收结果。
- 区分格式齐全与内容合格，同时控制模型调用成本。

### 3.6 师生角色与工程化集成

- 教师端：资源配置、题库管理、评分复核、学情统计。
- 学生端：章节学习、单选练习、作业拍照提交、实验报告上传、成绩反馈。
- 主观题及报告评分保留 Rubric 版本、模型原始输出、教师修改记录。
- 设置低置信或异常标记；教师复核结果作为最终成绩。
- 选型与排期需考虑 API 调用成本、开发周期、可维护性。

## 4. 优先级与必须保持的业务边界

原文“主要（技术）要求”共七项，注明“前5项要求优先实现”。这里的前五项指技术要求，不应直接理解为前五个功能模块：

1. 知识库与溯源：保留来源元数据、返回来源标识、回答可引用、无依据时拒答。
2. 单选题判分确定性：纯规则，不调用大模型，可复现、可审计。
3. RAG 课程约束：合适的中文嵌入、受约束检索生成、辅助研究定义对照及量化指标。
4. 手写作业 OCR 定位：原图并排、低置信标记、保留对应关系，不直接看图评分。
5. 评分可追溯与人机协同：Rubric 逐维结果、证据和理由、异常标记、教师终审、保留版本及历史。
6. 实验报告的规则检查与模型评分分层。
7. 测试与验证要求。

优先实现不表示第6、7项已被取消。教师端与学生端是任务书明确角色，其他角色尚未确认。

## 5. 测试、研究与交付

- 课程场景测试查询集：建议不少于50条。
- 评分小样本：建议不少于20份问答题或实验报告，由教师提供人工评分作对照。
- 技术要求写明完成 RAG 对照实验及 Rubric 评分一致性分析。
- 系统需留存基本可用性测试记录，并开展全流程联调和功能测试。
- 排期涉及的交付物：需求规格、开题报告、细化任务书、课程知识库、题库、Rubric、测试集、平台代码、研究数据与分析、毕业论文、答辩 PPT、系统演示、测试记录、API 成本记录及归档材料。
- “不少于50条/20份”是原文建议规模，不应改写为无条件硬性数量。

## 6. 原始进度安排

以下保留原文教学周，不根据当前日期推断具体日历时间或完成状态。

| 阶段 | 主要工作 | 支撑指标点 |
| --- | --- | --- |
| 秋季第14–15周 | 素材与教学流程分析、需求规格、RAG/OCR/评分流水线/可视化架构、开题报告与任务书细化 | 3.1、4.1、11.2 |
| 秋季第16–17周 | 教材/PPT解析、可溯源知识库、单选题库、Rubric初稿、RAG查询集 | 3.1、5.1 |
| 秋季第18–19周 | 前后端框架、用户与课程管理、题库录入、章节练习、规则判分、图谱前端 | 3.1、3.2 |
| 春季第3–4周 | 嵌入模型与向量库、按章RAG、引用约束、失败处理、初步对照实验 | 4.1、5.1 |
| 春季第5–6周 | 手写OCR、原图校对、低置信标记、Rubric逐维评分、教师复核 | 3.2、3.3 |
| 春季第7–8周 | Word/PDF报告解析、完整性检查、辅助评分、教师人工对照评分、一致性分析 | 3.2、3.3、5.1 |
| 春季第9–10周 | 联调、功能/可用性测试、研究数据整理、论文初稿 | 5.1、10.1 |
| 春季第11–12周 | 论文修改、答辩PPT、系统演示、代码/测试/API成本记录整理 | 10.1、11.2 |
| 春季第13–14周 | 论文定稿、查重、归档、答辩 | 10.1 |

## 7. 待确认事项与不能当作定论的内容

- 原文存在研究范围口径差异：“主要内容”第3项将 RAG 三组对照写为“辅助研究（选做）”，技术要求第7项则写“须……完成RAG对照实验和Rubric评分一致性分析”。保留差异，后续确定正式范围时由用户或指导教师明确，不擅自删除或扩大研究要求。
- 具体课程章节、教材版本、PPT/题库/参考答案/实验指南等实际素材尚未提供。
- 具体模型供应商、API配置与预算、向量数据库、前端框架、部署环境未确认。
- Rubric权重、分数范围、异常/低置信阈值、报告完整性规则细则未确认。
- 教学周对应日期、当前实际进度、人工评分样本获取方式未确认。
- 参考文献只按任务书记载，尚未检索核验真实性、完整书目信息或可用性；后续论文不可直接当作已核验文献引用。

## 8. 任务书参考文献（原文记录，未核验）

1. Shi Y, Yu X, Du H, et al. Research on the Construction of the Course AI Agent and the Knowledge Graph of the Geographic Information System[C]//Proceedings of the 2026 International Conference. ACM, 2026.
2. ASEAS: A Transformer-Based OCR and Retrieval-Augmented Framework for Automated Handwritten Academic Script Evaluation[J/OL]. Zenodo, 2026.
3. Zhang C, Sun L. Fine-grained Rubric-Aware Automated Scoring of Programming Short Answer Questions via Large Language Models in Vocational Education[C]//Proceedings of the 2026 International Conference. ACM, 2026.
4. Tang X, et al. Designing Reliable LLM-Assisted Rubric Scoring for Constructed Responses: Evidence from Physics Exams[J/OL]. arXiv:2604.12227, 2026.
5. 基于RAG的数据挖掘课程智能教学助手[J]. 计算机技术与发展, 2025(12):141-148.
6. 知识图谱赋能大学计算机基础课程教学研究[J]. 电脑知识与技术, 2025(10).

## 9. 仓库现状与本次变更

2026-12-07只读检查所见：

- 已有 Maven / Java 项目骨架，包路径为 `org.bupt.bysj`。
- `pom.xml` 声明 Java 21、Spring Boot 4.0.10，包含 Spring Boot starter、PostgreSQL runtime 和测试依赖。
- 存在应用入口、配置文件和测试文件；依赖声明不代表已验证运行或数据库连接，也不代表完整技术方案已定稿。
- 仓库原有暂存及未暂存改动；本次不修改这些源代码和配置，不执行提交。
- 本次新增 `AGENTS.md` 作为记忆入口及本文件作为项目背景记录；未开发或验证业务功能。

## 10. 后续确认记录

- 2026-12-07：用户提供总体任务书，要求做好记忆；首次记录时尚无任务书范围变更或新增技术选型确认。
- 2026-12-07：讨论师生登录功能后，用户明确学生账号按名单导入；不设置 `must_change_password` 字段，不要求首次登录修改初始密码；保留修改密码接口。

## 11. 当前师生认证方案（最新用户要求优先）

- 2026-12-07最新确认：用户要求“引入redis，每次刷新签发新refresh”，随后明确同时将refresh过期时间往后推。当前采用无状态access JWT + Redis管理refresh JWT轮换及滑动过期；覆盖此前双JWT完全无状态的要求。不使用HttpSession或数据库令牌表。
- access默认15分钟，refresh默认7天。每次刷新签发新access和新refresh，refresh从本次刷新重新计算7天。Redis按sid存当前jti，Lua原子替换并续期；旧refresh立即失效，同一旧令牌并发只成功一次；不设置绝对登录期限。
- 普通鉴权和当前用户只校验JWT，不查Redis或数据库；刷新校验JWT并原子更新Redis，不查用户表。用户数据库仅用于登录和修改密码。
- 角色写入签名JWT；禁用/删除账号、修改角色不会自动同步已有JWT身份快照，滑动刷新可持续延续该快照。退出撤销当前sid的refresh（包括后继），改密事务内撤销请求Cookie对应的登录；其他登录不撤销，改密未带Cookie则无法撤销登录。已有access持续有效到期，前端退出时删除access。
- Redis连接失败/超时返回503且不放行refresh；改密撤销失败回滚密码更新。刷新401不写Cookie，避免并发失败覆盖成功Cookie。Redis状态丢失或刷新成功后响应丢失可能要求重新登录。
- 统一响应R保留；登录、刷新返回R<String>，data直接是access字符串，refresh放HttpOnly Cookie。
- auth精简为AuthController、AuthService、JwtService、SecurityConfig、User、Role、UserRepository七个主要类。去掉独立响应DTO、Principal、额外配置包装、会话及令牌存储类；控制器内仅保留两种参数校验请求record。
- common保留R、错误码、业务异常与全局异常处理。
- 用户取消全部本地CSV导入功能，不新增替代导入接口；已有账号保存BCrypt密码哈希，不强制首次改密，保留主动修改密码接口。
- Redis连接直接填写application.properties，预设localhost:6379、database=0、空密码、2秒连接/操作超时，由用户填写实际值。
- 数据库连接直接填写application.properties，预设地址jdbc:postgresql://localhost:5432/bysj、用户名postgres、密码YOUR_DATABASE_PASSWORD，实际值由用户填写。JWT_SECRET仍按环境变量配置。
- V1迁移保留原校验和，V2移除auth_refresh_token和auth_session表，保留sys_user；旧格式令牌升级后需重新登录。
- 用户明确允许先改完代码再统一测试。Redis本轮22项测试全部通过，Maven package成功；覆盖8并发刷新仅1次成功、旧token重放拒绝、JWT/Redis滑动期限、退出撤销、Redis故障拒绝及改密回滚。只读审查未发现实质问题。测试使用H2和自动启动的随机端口Redis进程，不连接用户业务数据库/Redis；REDIS_SERVER指定redis-server可执行文件，不设置则从PATH查找。
- Java 21 / Spring Boot 4.0.10；本机JDK21为C:/Users/10522/.jdks/jdk-21.0.12+8，系统默认java曾为19，运行时确认JAVA_HOME与PATH。
- 2026-12-07：用户要求“做一个前端界面验证登录功能”，并选择同源静态页面（选项1）。现已新增Spring Boot托管的HTML/CSS/JavaScript页面，应用启动后访问 `/`；支持师生账号登录、身份展示、当前用户验证、刷新、重载恢复、退出及错误反馈。access只存内存，POST前重新获取CSRF，页面内刷新合并，支持Web Locks时串行处理同源认证POST。具体接入见docs/auth-usage.md，后端设计见docs/auth-jwt-design.md。
- 页面本轮23项Maven测试通过、package成功；使用隔离H2及独立Redis完成浏览器端错误密码、学生/教师身份、获取用户、刷新、重载恢复、退出后重载验证，390px窄屏检查无横向溢出；未连接业务数据库或Redis。默认应用仍不提供账号，演示账号仅在临时预览进程内创建。

## 12. 历史验证记录（不代表当前实现）

- 引入Redis之前，完全无状态版本17项测试通过、Maven package成功；当时refresh可复用、不续期，现已被本轮轮换和滑动过期要求替代。

- 旧有状态版本曾在H2和隔离PostgreSQL17.10上通过26项测试及真实HTTP验证；移除CSV导入后通过21项测试。之后曾替换为完全无状态版本，现采用第11节的Redis轮换方案；旧版本撤销语义不作为当前依据。
- 历史测试仅使用临时数据库和虚构账号，临时服务已关闭，未配置或修改用户的实际业务数据库。工作区改动未提交Git。

## 13. 2026-12-08 登录页面与统一响应更新

- 用户本轮要求：“重新基于代码生成一个登陆页面”，随后追加“帮我把返回格式全部改成R”。这是本轮变更依据。
- 开始本轮时，代码已迁移到独立 `auth/` 模块，接口为 `/auth/login`、`/auth/refresh`、`/auth/info`、`/auth/logout`；双令牌改为 JSON 请求/响应、用户表为 `users`、access 鉴权查询 Redis、刷新查询用户表。本轮按实际代码适配，这些先存代码差异属于观察到的实现状态，不应视为用户重新确认全部架构。第11节中旧接口和 Cookie 方案不再描述当前实现。
- 已实现：重做原生 HTML/CSS/JS 登录页面，浅色绿系双栏与窄屏布局，支持登录、密码显示、账号帮助、师生身份、个人信息、刷新及退出。仅在内存持有双令牌；刷新/关闭页面后重新登录；页面明确提示此行为。当前只展示账号信息，未实现课程业务首页跳转。
- 已实现：四个认证接口、Security 鉴权错误与全局异常统一返回 R。成功 code 为字符串 `200`；失败为字符串状态码并使用对应 HTTP 状态。登录和刷新均为 `R<LoginResponse>`，双令牌位于 data。用户信息不再序列化 password 哈希。
- 配套修复：匿名放行首页及页面 CSS/JS；请求参数非空校验；不存在账号返回认证错误；JWT 读取键与现有 `auth.jwt.*` 配置对齐；补充 validation、PostgreSQL 驱动与测试用 H2 依赖；JWT 签发明确使用 HS256（真实签发测试复现原先无法选取签名密钥）。未修改实际数据库或 Redis 数据。
- 运行时仍需设置有效 JWT_SECRET：原配置中的示例默认值不足32字节。测试使用独立32字节测试密钥，不将测试配置打入生产包。用法以 `docs/auth-usage.md` 为准；旧设计文档是历史记录。
- 本轮验证结果：`auth` 模块20项Java测试通过，10项JavaScript交互测试通过，Maven package成功。Java测试使用隔离H2和Redis mock，未验证真实业务库或真实Redis联调。浏览器检查密码切换、账号帮助和390px窄屏（无横向溢出）。

## 14. 2026-12-08 用户手动测试准备

- 用户最初要求通过真实数据库验证，随后明确纠正为“你更改前端就行了，然后给我前端启动的方式，并加入测试数据，我自己测试”。据此停止自动接口验证，后续保留前端接入与手动测试数据准备范围，不继续修改后端。
- 当前用户启动的应用端口为8000，前端由同一Spring Boot应用托管，访问 http://localhost:8000/，无需单独前端进程。早先8765只是静态预览。
- 已向用户当前配置的真实 PostgreSQL `postgres.cskg.users` 加入 student01（STUDENT）和 teacher01（TEACHER），用于用户手动测试；密码以BCrypt保存，测试登录信息见 `docs/login-manual-test.md`。保留测试数据，不自动删除。
- 已保存 `docs/sql/login-demo-data.sql`，只在同名账号不存在时插入，不覆盖已有账号。中断自动验证前创建的两条随机临时账号已精确删除；对应临时Redis会话无残留。未更改其他账号。
- 自动验证已中断，不将本轮记为完整真实数据库测试通过。由用户自行在页面完成后续测试。

## 15. 2026-12-08 Refresh Cookie 与 CSRF（当前最新要求）

- 用户明确要求“Refresh Token 使用 HttpOnly Cookie，加上csrf防护”。这次请求授权前后端认证流程调整，覆盖第13、14节中的双令牌内存方案与上轮仅前端准备的范围。
- 已实现：登录和刷新仍返回 R<LoginResponse>，但JSON仅序列化data.accessToken；refreshToken通过HttpOnly Cookie下发，前端不再读取、保存或通过JSON提交它。Cookie名refresh_token，Path=/auth，SameSite=Lax，host-only，Max-Age=7天；刷新成功续期，刷新失败不改写Cookie。
- 已实现：启用Spring Security CSRF，所有非安全方法均校验。GET /auth/csrf提供R包装的headerName/token；CookieCsrfTokenRepository使用HttpOnly的XSRF-TOKEN Cookie，Path=/，SameSite=Lax，不使用HttpSession。默认XOR处理保留。登录和退出后清除CSRF Cookie；所有POST之前重新获取token并通过X-XSRF-TOKEN提交。失败返回R和HTTP403。
- 已实现：Access Token仍仅保存在页面内存；刷新页面时用Cookie恢复登录；页面内刷新请求合并，支持Web Locks时跨同源标签页串行处理CSRF获取及认证POST；退出成功清空Cookie和Access，服务异常保留状态供重试。
- 与本次轮换流程相关的修复：Refresh JWT加入随机jti，避免同一秒内生成完全相同的刷新令牌，使Redis原子比较轮换可区分前后令牌。
- 本地当前是HTTP服务，application.properties的auth.cookie-secure默认false以便手动测试；HTTPS部署设置AUTH_COOKIE_SECURE=true。Controller/Security配置缺省仍为true，HttpOnly始终启用。保留用户数据库/Redis配置与账号数据，本轮未操作业务服务或业务数据库。
- 验证：29项Java隔离测试、13项JavaScript测试通过，Maven package成功。覆盖真实Security/CSRF过滤链、Cookie与请求头配对、Cookie属性、JSON不泄露refresh、失败不覆盖Cookie、退出清除、HTTP本地配置、JWT签发和jti唯一性、页面自动恢复与CSRF请求；数据库使用H2、Redis/UserService使用mock。需用户重启当前应用、Ctrl+F5后自行验证真实环境，见docs/login-manual-test.md。

## 16. 2026-12-08 JwtService Redis 原子操作

- 用户要求“jwtService中的redis都替换成原子操作”，随后要求“先写代码，最后一起测试”。本轮修改范围为 JwtService 与对应测试。
- 当前源码观察：本轮开始时 CSRF 已关闭，Cookie 名为 refreshToken，Refresh JWT 不含 jti；前端退出不带 Access，但后端退出要求认证。以上是既有代码状态，与第15节历史记录不同，不代表本轮新增要求或已修复内容。
- 已实现：保留 refresh:{sid} Hash 的 token/userId 结构。登录用 Lua 原子创建会话并设置7天TTL，已有同名键时拒绝覆盖；刷新用 Lua 原子校验当前令牌并读取 userId，再查询数据库，最后用 Lua 再次比较令牌与 userId、替换令牌并续期；退出用 Lua 比较令牌后删除。
- Access 校验的 EXISTS 单命令本身已是原子操作，保留原生调用。Redis脚本保证各段Redis操作不被其他请求穿插，不把数据库查询、JWT签发或HTTP响应变成跨系统事务。
- 已实现：Refresh JWT新增随机jti，确保同一秒内轮换仍产生不同令牌，旧令牌重放和同一令牌并发刷新仅允许一次成功；保留旧令牌退出不撤销已轮换会话的现有语义。
- 新增 JwtServiceRedisTests 共13项真实Redis隔离回归，覆盖会话与TTL同时可见、8并发刷新仅1成功、同秒令牌唯一性及重放拒绝、续期、数据库异常不消费令牌、查询期间会话删除或用户ID变更、退出与刷新竞争、不同登录隔离等。测试自动启动随机端口Redis，设置 REDIS_SERVER 指定可执行文件（未设置则从PATH查找），结束时停止临时进程；不使用业务数据库或Redis。
- 验证：13项Redis回归和3项应用隔离测试通过，使用指定测试集的 Maven package 成功；只读独立审查未发现实质问题。复现命令：设置 REDIS_SERVER 后运行 `mvn -f auth/pom.xml -Dtest=JwtServiceRedisTests,AuthApplicationTests package`。
- 全量测试本轮为41项，17失败、1报错；失败/报错测试名称与修改前基线的18项完全一致，均在原 AuthResponseTests 中，主要来自测试仍依赖旧版CSRF接口。未将全量测试记录为通过，也未为通过旧测试而扩展本轮修改范围。

## 17. 2026-12-08 独立 Vue 平台前端

- 用户要求“删除所有的测试和前端页面。然后用vue写一个前端页面，放在根目录下，这是整个项目的前端，不止包含登录功能，要求能兼容后续的接口”。本轮据此移除旧静态HTML/CSS/JS、auth/src/test全部源码及资源、两个pom的测试依赖、旧手动测试说明与演示账号SQL、旧构建产物；未删除数据库中的账号。
- 已建立根目录 frontend/，与 auth/ 同级；技术为 Vue 3、TypeScript、Vite 6、Pinia、Vue Router。项目界面名“知序”是本轮前端设计命名，不改变毕业设计正式题目。前端默认5173，开发代理/auth和/api到8000，不再由Spring Boot托管页面。
- 已实现前端：登录、Cookie恢复、个人资料、携带Access退出、字符串/数字R响应处理、401仅刷新重试一次、超时/取消、FormData及下载基础请求、站内回跳、角色路由守卫、Web Locks认证串行化、BroadcastChannel账号事件、跨账号旧请求隔离。Access仅存内存。
- 已建立平台页面与导航：工作台、知识探索、章节练习、课程问答、课后作业、实验报告、学习反馈；教师可见资源管理、题目管理、评分复核、学情统计。业务接口尚不存在，对应页面是明确空状态，未实现答题判分、上传评分或知识图谱等后端功能，也不伪造学习成绩或AI回复。
- 后续端点集中在 frontend/src/api/endpoints.ts，领域DTO适配在 api/platform.ts，未配置端点不发送请求。分页与问答字段只是前端适配约定，具体后端仍需确认；角色守卫不能替代后端鉴权。
- 当前后端CSRF仍关闭，前端可选VITE_CSRF_ENDPOINT仅供后续后端启用后接入。当前Controller读取auth.cookie.secure而配置文件为auth.cookie-secure，本轮未修改该业务配置；HTTP本地启动应传 --auth.cookie.secure=false，HTTPS使用true。
- 验证：npm run build通过（包含vue-tsc类型检查），auth模块Maven package通过且输出No tests to run；独立只读审查提出的账号切换竞态已修正后重新构建通过。未新增测试套件，未调用真实业务数据库/API进行自动联调。
- 浏览器检查被自动审批拦截，原因是连接器需要本地地址授权。用户明确回复“先交付代码，我自行查看”，据此停止浏览器检查，关闭临时Vite和隔离响应服务；不能把本轮记录为浏览器视觉或真实接口联调通过。
- 启动与扩展文档为根目录README.md和frontend/README.md，旧docs/auth-usage.md已标注历史状态。依赖已安装并生成package-lock.json，后续从frontend执行npm run dev即可。
