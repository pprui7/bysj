# 练习模块接口与实施进度

2026-12-08：ExerciseController、PracticeController、SubmissionController 代码已完成，四张业务表已创建。遵照用户要求，每完成一个Controller停止，测试安排在全部Controller代码完成后；当前不声称接口、编译或运行验证通过。

## 数据库

当前连接为 PostgreSQL 的 postgres 数据库、cskg schema。保留用户现有 exercise 表，字段以用户提供且本轮只读核对的结构为准。

建表脚本：`docs/sql/practice-schema.sql`。四张表为 practice、practice_question、practice_submission、practice_answer；无 sort/sort_no 字段，题目查询按既有 chapter_no、question_no、id 稳定排序。脚本是一次性建表，需在单个事务中执行，当前数据库已执行，勿重复运行。

- practice：发布信息、所选题目所属章节数组、题数、满分；题目集合由 practice_question 明确记录。
- practice_question：练习关联题库与单题分值，不保存快照；同一练习不可重复包含同一习题。
- practice_submission：学生提交汇总；同一学生每次练习最多一条提交。
- practice_answer：逐题作答与评分；未答使用 NULL、false、0。

## 当前代码结构

`auth → practice → common`，auth 同时直接依赖 common。common 提供 R、业务异常、错误码、全局HTTP异常处理与JSON响应写入；认证过滤器仍在 auth。auth 是唯一启动入口，显式导入 PracticeModuleConfiguration、GlobalExceptionHandler 和 JsonResponseWriter，practice 为普通 JAR。原 auth 内 common 包已删除。

新模块使用 MyBatis-Plus Boot 4 starter 3.5.19 和分页插件，版本集中在父 POM。题库查询用 BaseMapper，练习联表查询、PostgreSQL数组写入和当前题库联表读取使用MyBatis XML，不重复引入另一套MyBatis starter。XML位于practice/src/main/resources/mapper，由MyBatis-Plus默认mapper-locations加载。

发布使用命名为practiceTransactions的TransactionTemplate，内部JdbcTransactionManager使用同一DataSource，隔离级别REPEATABLE_READ、超时30秒。它不是另一个PlatformTransactionManager Bean，因此不会导致Spring Boot的JPA事务管理器自动配置退让；发布流程只访问MyBatis，不混用JPA写操作。

新增模块后，首次运行 auth 前需要从根目录安装模块依赖。以下是后续统一编译/测试阶段可执行的命令，本轮未执行：

```powershell
mvn install -DskipTests
mvn -f auth/pom.xml spring-boot:run "-Dspring-boot.run.arguments=--auth.cookie.secure=false"
```

## ExerciseController

所有请求携带 `Authorization: Bearer <accessToken>`，仅 STUDENT、TEACHER 可访问，沿用现有 JWT/Redis 校验。按用户最新确认，列表和单题接口均支持 `includeAnswer`，默认false；学生传true可以取得答案，教师无论开关值均返回答案。两者都不返回source_text等来源信息。不存在的章节返回空分页。

教师发布页使用 `GET /api/exercises/chapters` 获取题库中已有的章节编号，返回 `R<List<Integer>>`，编号升序且去重。仅教师可访问；空题库返回空数组。

教师录题页使用 `GET /api/exercises/knowledge` 获取 `chapter`、`section`、`knowledge_point` 的层级选项，返回 `R<List<ExerciseKnowledgeView>>`，每行包含 `chapterNo`（chapter.id）、`chapterName`、`sectionId`、`sectionName`、`knowledgePointId`、`knowledgePointName`；没有下级记录的章或节，其下级字段为 null。使用当前数据库连接的 schema 搜索路径查找这三张表。

教师可调用 `POST /api/exercises` 插入单选题。请求包含 `chapterNo`、`sectionId`、`knowledgePointId`、`stem`、`optionA`—`optionD` 和 `answer`（A/B/C/D）。服务端核对三层关联，从 `knowledge_point` 读取规范名称写入 `exercise.knowledge_point`，将所选节与知识点 ID 分别写入 `exercise.section_id`、`exercise.knowledge_point_id`。章内题号取当前最大值加一，在同章写入事务锁下分配。题目来源字段使用唯一的教师录入标识。

题库列表、单题、发布候选和练习详情均返回 `sectionId`、`sectionName`；节名称取自 `section` 表。教师发布页通过 `GET /api/exercises/chapter/{chapterNo}/candidates` 获取该章全部候选题，按节筛选、整节/整章选择和逐题取消。

教师可调用 `POST /api/exercises/import`（`multipart/form-data`，文件字段 `file`）批量导入单选题，返回 `R<Integer>`，data 为成功导入题数。CSV 优先按 UTF-8 解码，解码失败时按 GB18030 解码，兼容 Excel 保存的 GBK 中文 CSV；另支持 XLSX 和 XLS，Excel 读取第一个工作表。文件不超过 5 MB，每次最多 500 题。首行必须依次为 `章,节,知识点,题目,A,B,C,D,正确答案`，前三列可填写三张层级表中的名称或对应 ID，同一行应统一使用名称或 ID，正确答案为大写 A/B/C/D。空行跳过；字段为空、正确答案非法、层级不匹配时返回 HTTP 400，每个出错行列出行号及该行所有问题，不再只显示前10行。列数错误在解析时返回对应行号。整份文件不写入；全部校验通过后在一个事务内按章分配题号并批量插入。教师页面提供带 UTF-8 BOM 的 CSV 空模板，Excel 也可按相同九列表头填写。

### 习题列表及按章筛选

```http
GET /api/exercises?page=1&size=20
GET /api/exercises?chapterNo=1&page=1&size=20
GET /api/exercises?chapterNo=1&page=1&size=20&includeAnswer=true
```

page 为正整数，默认1；size 为1—100，默认20；chapterNo 可省略，传入时必须是正整数。直接返回 `R<Page<ExerciseView>>`，不再使用 PageResult。请求参数仍为 page，响应当前页字段为 current。以下示例仅展示 Page 的主要字段，实际序列化可能包含其额外属性：

```json
{
  "code": "200",
  "message": "操作成功",
  "data": {
    "current": 1,
    "size": 20,
    "total": 1,
    "pages": 1,
    "records": [
      {
        "id": 12,
        "chapterNo": 1,
        "questionNo": 1,
        "questionType": "single_choice",
        "sectionId": 1,
        "sectionName": "计算机基础",
        "knowledgePoint": "计算机基础",
        "stem": "示例题干",
        "options": {"A": "选项一", "B": "选项二", "C": "选项三", "D": "选项四"}
      }
    ]
  }
}
```

以上是假数据示例，并非实际接口调用结果。教师或includeAnswer=true时，在每个题目上额外包含 `"answer": "A"`（原题缺答案则省略）。按当前用户修改，响应不包含knowledgePointId，实体保留该数据库字段映射。列表不静默过滤异常题型；发布阶段拒绝非单选或选项/答案不完整的数据并反馈具体题号。

### 按 ID 查询单题

```http
GET /api/exercises/12
GET /api/exercises/12?includeAnswer=true
```

成功时 data 为上述单个题目对象，不套分页。ID 是 exercise.id，必须为正整数。

- 数值参数格式错误、非正数、size超过100、includeAnswer不能转换为布尔值：HTTP400，R.code=`400`。page超出实际页数则返回空records。
- 无有效登录：HTTP401。
- 非师生角色：HTTP403。
- ID 不存在：HTTP404，`{"code":"404","message":"习题不存在","data":null}`。

## PracticeController

### 发布练习（仅教师）

```http
POST /api/practices
Authorization: Bearer <accessToken>
Content-Type: application/json
```

```json
{
  "title": "第一、二章练习",
  "description": "完成本次章节复习",
  "chapterNos": [1, 2],
  "exerciseIds": [12, 35],
  "deadline": "2026-12-15T23:59:59+08:00"
}
```

- title必填，最多200字符；description可空，最多10000字符。
- chapterNos必填，1—100项，每个值在1—32767之间；服务端去重并按章节排序。
- exerciseIds必填，1—5000个题库ID，不得重复；每个ID必须存在且属于chapterNos。仅这些题目会加入练习，每个所选章节至少包含一道题。
- questionScores为可选的逐题分值列表，省略、null或空数组表示所有题目默认1分；只需传要覆盖的题目，其余仍为1分。取代原统一分值参数scorePerQuestion。
- questionScores每项包含exerciseId（题库exercise.id，不是题号或practice_question.id）和score。ID必须为正整数且包含在exerciseIds中，同一ID不能重复；score必填，至少0.01，最多8位整数和2位小数。空列表项、缺字段、非法分值、范围外ID或重复ID均返回400，整次发布不保存。
- 总分按每道题最终分值求和，不能超过99999999.99；保存的逐题分值和总分使用同一份计算结果。
- deadline可空；有值时必须是未来时间，带时区偏移。
- 发布者ID来自登录身份，不接受客户端指定。
- 仅发布 exerciseIds 指定的题目。空章节、非单选题、空题干、缺少选项、无效标准答案均返回HTTP400，不跳过所选题目。当前表约束仍以 CHAPTER 模式保存所属章节数组，实际题目集合以 practice_question 为准。
- 错误message包含问题章节、题号与ID，不包含SQL或数据库异常信息。
- 在一个事务中保存practice及所有practice_question。每200道题批量插入一次，全部批次仍属于同一事务。
- 不保存练习快照。practice_question只保存id、practice_id、exercise_id、score；发布后题目集合和分值固定，题干、选项及答案从exercise读取当前值。题库新增题目不会自动加入已发布练习，修改已关联题目会影响练习详情。不设置sort字段。

只覆盖个别题目的请求示例（假设题库ID 12和35均属于第1、2章）：

```json
{
  "title": "第一、二章练习",
  "chapterNos": [1, 2],
  "exerciseIds": [12, 35],
  "questionScores": [
    {"exerciseId": 12, "score": 2},
    {"exerciseId": 35, "score": 3.5}
  ]
}
```

exerciseIds 明确列出所有要发布的题目；questionScores 仅覆盖个别题目的分值，其余所选题目均为1分。

成功返回`R<PracticeSummaryView>`。下面是假数据示例（全部使用默认1分），非实际发布结果：

```json
{
  "code": "200",
  "message": "操作成功",
  "data": {
    "id": 10,
    "title": "第一、二章练习",
    "description": "完成本次章节复习",
    "selectionMode": "CHAPTER",
    "chapterNos": [1, 2],
    "publisherId": 2,
    "questionCount": 100,
    "totalScore": 100,
    "publishedAt": "2026-12-08T12:00:00Z",
    "deadline": "2026-12-15T23:59:59+08:00",
    "submitted": null,
    "myScore": null
  }
}
```

教师没有学生提交状态，submitted和myScore为null。时间由PostgreSQL timestamptz存储为时间点，返回的时区偏移可能与请求不同。

### 查询练习列表（师生）

```http
GET /api/practices?page=1&size=20
```

返回`R<Page<PracticeSummaryView>>`，主要分页字段为current、size、total、pages、records。每条记录与上述发布响应data结构相同。按发布时间和ID降序；page至少1，size为1—100，默认1/20。

学生查询时通过自己的登录ID关联practice_submission：未提交时submitted=false、myScore=null；已提交时submitted=true、myScore为实际得分。教师这两个字段均为null。所有师生可查询全部已发布练习，包括已截止练习。

### 查询具体练习（师生）

```http
GET /api/practices/10
```

返回`R<PracticeDetailView>`。data包含与列表相同的练习信息，以及questions数组：

```json
{
  "questions": [
    {
      "practiceQuestionId": 101,
      "exerciseId": 12,
      "chapterNo": 1,
      "questionNo": 1,
      "questionType": "single_choice",
      "sectionId": 1,
      "sectionName": "计算机基础",
      "knowledgePoint": "计算机基础",
      "score": 1,
      "stem": "示例题干",
      "options": {"A": "选项一", "B": "选项二", "C": "选项三", "D": "选项四"}
    }
  ]
}
```

此处仅展示新增的questions字段。题目通过practice_question与exercise联表查询，按当前章节、题号、原题ID排序。教师题目包含answer；学生练习详情不包含answer，仍可通过习题接口的includeAnswer=true查看题库答案。练习详情目前没有includeAnswer参数。所有详情均不返回source_text等来源原文。

练习不存在返回HTTP404及`{"code":"404","message":"练习不存在","data":null}`；学生发布返回403，未认证返回401，非法参数返回400。

## 后续边界

本轮停止于SubmissionController。三个Controller代码均已写入，下一阶段为统一编译和测试。全部题目自动评分，不引入人工评分。统一测试阶段按分阶段计划执行。本阶段未真实发布练习，也未启动应用、编译或运行测试。后续按用户要求执行了删除快照列的表结构迁移，见下文。

## 2026-12-08 移除练习快照

用户明确不需要练习快照。当前数据库已执行 `docs/sql/practice-remove-snapshot.sql`，删除question_snapshot列；新建库使用更新后的practice-schema.sql。发布只记录题目关联与分值，详情实时关联exercise，不保留历史题目版本。

后续提交评分将读取提交时exercise中的标准答案，不自动重算已有提交成绩。因此题库改答案后，不同时间提交的学生可能依据不同答案评分。提交接口按此规则实现；本轮未运行测试。

## SubmissionController

所有请求携带Authorization Bearer令牌。用户身份从登录上下文获取，客户端不传studentId、teacherId或评分结果。列表直接返回R<Page<...>>，请求page默认1、size默认20且最大100。

| 方法与路径 | 功能 | 权限 |
| --- | --- | --- |
| POST /api/practices/{practiceId}/submissions | 提交答案并自动评分 | 学生 |
| GET /api/practices/{practiceId}/submissions/me | 查看本人提交结果 | 学生 |
| GET /api/practices/{practiceId}/submissions/{submissionId} | 指定提交详情 | 发布教师 |
| GET /api/practices/{practiceId}/rankings | 单次练习排名 | 师生 |
| GET /api/practices/{practiceId}/statistics | 单次练习结果统计 | 发布教师 |

### 提交示例

```http
POST /api/practices/10/submissions
Content-Type: application/json
Authorization: Bearer <accessToken>
```

```json
{
  "answers": [
    {"practiceQuestionId": 101, "answer": "A"},
    {"practiceQuestionId": 102, "answer": "B"},
    {"practiceQuestionId": 103, "answer": null}
  ]
}
```

practiceQuestionId来自练习详情，不是exerciseId。答案仅接受大写A/B/C/D或null；遗漏题目与null均视为未答。answers必传，空数组表示整份未答，也会占用一次正式提交。重复题目、练习范围外的题目、空数组元素、非法选项返回400。

一次学生提交只生成一条practice_submission和每题一条practice_answer。按当前exercise答案匹配，答对得发布时practice_question.score，答错/未答零分。提交采用REPEATABLE_READ事务，题目读取、评分、汇总及所有明细同事务；明细按200条批量插入。若当前题库已经变成非单选、答案/选项缺失，或练习题数/分值不一致，返回409且不保存。

以下响应为假数据示例，不是实际测试结果：

```json
{
  "code": "200",
  "message": "操作成功",
  "data": {
    "submissionId": 501,
    "practiceId": 10,
    "studentId": 3,
    "questionCount": 3,
    "correctCount": 1,
    "unansweredCount": 1,
    "score": 2,
    "maxScore": 4,
    "submittedAt": "2026-12-09T02:30:00Z",
    "chapters": [
      {"chapterNo": 1, "correctCount": 1, "questionCount": 3, "accuracyPercent": 33}
    ],
    "answers": [
      {"practiceQuestionId": 101, "answer": "A", "isCorrect": true, "score": 2, "correctAnswer": "A"},
      {"practiceQuestionId": 102, "answer": "B", "isCorrect": false, "score": 0, "correctAnswer": "C"},
      {"practiceQuestionId": 103, "answer": null, "isCorrect": false, "score": 0, "correctAnswer": "D"}
    ]
  }
}
```

重复提交统一返回HTTP409，message为“已提交该练习，请勿重复提交”，不读取旧答案进行比较，也不返回原提交结果。并发通过(practice_id, student_id)唯一约束保证只有一条提交；冲突事务完整回滚后，新事务确认提交记录存在并返回相同409提示。已有提交时，即使截止或题库已修改仍提示已提交；首次提交在截止时间及之后返回409“练习已截止”。请求格式和Bean Validation仍先于业务处理，非法请求参数返回400。前端可调用GET /api/practices/{practiceId}/submissions/me查询已保存结果。

### 本人结果与教师查询

```http
GET /api/practices/10/submissions/me
GET /api/practices/10/submissions/501
```

本人结果与提交响应结构相同，未提交返回404。结果中的unansweredCount和chapters由后端计算；每章accuracyPercent为正确题数除以该章题数后四舍五入为整数百分比。

指定提交必须同时属于路径中的练习，且当前教师为发布者；非发布教师返回403，其他练习的提交ID返回404。提交时将判分所用答案写入practice_answer.correct_answer；提交响应、本人结果及教师详情均以correctAnswer字段返回。已有作答、正确答案、是否正确和得分均读取保存记录，不重算；旧记录若没有保存正确答案，该字段省略。作答明细按当前练习题目顺序返回，缺少题库内容的历史明细排在末尾。

### 排名示例

```http
GET /api/practices/10/rankings?page=1&size=20
```

返回R<Page<PracticeRankingView>>，主要字段示例：

```json
{
  "code": "200",
  "message": "操作成功",
  "data": {
    "current": 1,
    "size": 20,
    "total": 5,
    "records": [
      {"rank": 1, "displayName": "学生甲", "score": 4, "isMe": false},
      {"rank": 1, "displayName": "学生乙", "score": 4, "isMe": true},
      {"rank": 3, "displayName": "学生丙", "score": 2, "isMe": false},
      {"rank": 4, "displayName": "学生丁", "score": null, "isMe": false},
      {"rank": 4, "displayName": "学生戊", "score": null, "isMe": false}
    ]
  }
}
```

MyBatis XML从所有STUDENT账号出发关联该练习的提交，使用RANK在分页前计算名次；已提交者按得分降序，同分并列且跳号（1、1、3），未提交者排在所有已提交者后并共享最后一名，score为null。提交时间和ID只稳定同分展示顺序，未提交者按用户ID排序。仅练习发布教师的排名响应为已提交行附加submissionId，可用于查看提交详情；其他师生不收到该字段。公开榜单不返回其他学生的账号、用户ID或逐题答案。

### 结果统计

`GET /api/practices/{practiceId}/statistics` 仅发布教师可用。按已提交学生计算，未提交学生不进入分母；每章总正确率为该章正确次数除以该章作答记录数，未答记录计入分母。得分率按练习满分分成 0-<20%、20-<40%、40-<60%、60-<80%、80-100% 五档。错题 Top 5 以错误或未答次数降序排列；同次数按练习题 ID 排序。

返回 `R<PracticeStatisticsView>`：`submissionCount` 为已提交人数，`chapters` 为 `{chapterNo, correctCount, attemptCount, accuracyPercent}`，`scoreBuckets` 为 `{bucket, studentCount, sharePercent}`（bucket 取 0-4，始终返回五档），`wrongTop5` 为 `{practiceQuestionId, wrongCount, wrongRatePercent}`。百分比均由后端四舍五入为整数；无提交时章节次数及五档人数为 0，错题榜为空。统计读取在同一 REPEATABLE_READ 事务内完成。

本阶段未修改数据库结构、未提交真实答案、未编译或运行测试。仅完成代码和XML静态检查；并发、事务回滚、分页排名与权限行为仍待统一验证。

### 学生错题

`GET /api/wrong-questions/filters` 返回章、节、知识点层级选项，结构与题库知识点接口相同。`GET /api/wrong-questions?page=1&size=10&sort=count` 返回当前登录学生的错题分页，支持可选参数 `chapterNo`、`sectionId`、`knowledgePointId`。仅 STUDENT 可访问，学生 ID 从认证信息取得，不能在请求中指定其他学生。

错题以题库题目 ID 合并，来自已提交练习中 `is_correct=false` 的记录；未作答与答错统一计入错误次数。`sort=count` 按错误次数降序，同次数按题目 ID 排序；`sort=knowledge` 按章、节、知识点 ID 和题目 ID 升序。每条记录包含 `question`、`wrongCount`、`practices`；来源练习给出 `practiceId`、`title`、`submittedDate`，日期按北京时间精确到日。总数、排序及分页由后端完成，单页最多 100 题。

### 练习类型与题库自学

数据库字段沿用已添加的拼写 `pratice_type`：0 表示私人自学，1 表示教师发布。现有数据应按 `docs/sql/practice-type-migration.sql` 根据发布者角色回填，并设置默认值 1。接口响应使用 `practiceType` 字段。

`GET /api/practices?type=1` 返回教师发布的练习；学生使用 `type=0` 只查询自己生成的自学练习，教师不能查询该类型。默认 `type=1`。`GET /api/exercises/chapters` 和 `GET /api/exercises/chapter/{chapterNo}/candidates` 允许学生加载章节与候选题。学生通过 `POST /api/practices/self-study` 提交 `{ "title": "第八章自测", "chapterNos": [8], "exerciseIds": [101, 102] }`；标题必填，最多 200 字符。后端验证题目归属和可判分性后，仅用勾选题目生成私人练习，每题 1 分，最多 5000 题。生成后复用现有作答、提交、结果和错题接口；自学练习只允许创建者读取和提交，不提供全班排名或教师统计。

自学练习不设置截止时间，提交时不执行截止判断；学生页面不显示截止信息或排名入口。
