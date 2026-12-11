# 知序 · 计算概论教学与实践平台

本科毕业设计《面向〈计算概论〉的智能体辅助教学与实践平台设计与实现》。项目需求与历史决策见 [PROJECT_MEMORY.md](PROJECT_MEMORY.md)。

## 项目结构

```text
bysj/
├── frontend/       Vue 3 项目前端，独立开发和构建
├── auth/           Spring Boot 认证服务，默认端口 8000
├── practice/       题库、练习发布、提交与排名接口
├── common/         统一响应与异常处理
├── docs/           使用说明与设计记录
└── PROJECT_MEMORY.md
```

## 启动前端

需要 Node.js 20.18 或更新版本。

```powershell
cd frontend
npm install
npm run dev
```

浏览器访问 **http://localhost:5173/**。后端在8000端口启动后，Vite将 `/auth` 与 `/api` 请求代理到后端。前端现在独立运行，8000端口不再托管登录页面。

## 启动后端

配置 `auth/src/main/resources/application.properties` 中的数据库、Redis及JWT密钥后，使用Java 21启动 `auth` 模块。HTTP本地开发需按Controller实际读取的属性关闭Secure Cookie：

```powershell
mvn install -DskipTests
mvn -f auth/pom.xml spring-boot:run "-Dspring-boot.run.arguments=--auth.cookie.secure=false"
```

如果通过IDE启动，将 `--auth.cookie.secure=false` 放到程序参数中。当前配置文件中的 `auth.cookie-secure` 与控制器的 `auth.cookie.secure` 不是同一个配置键。HTTPS部署应使用 `auth.cookie.secure=true`。

登录使用数据库中已有账号，不提供自动注册或自动创建账号。不要在前端配置中存放JWT签名密钥或数据库凭证。

## 当前功能

- 已接入：账号密码登录、Cookie恢复登录、个人信息、401自动刷新、退出登录。登录后按角色进入独立的学生首页 `/student` 或教师首页 `/teacher`，两端导航与练习页面分开。
- 同一浏览器的不同标签页可分别登录教师和学生。新标签页显示登录页，已有标签页刷新后恢复自己的账号；升级后的旧登录状态需重新登录。
- 学生端：章节练习列表与详情、单选作答与一次提交、成绩与逐题回顾、排名、题库按章节/ID查询及主动查看答案。
- 教师端：题库浏览、按章发布练习、个别题目分值与截止时间、练习详情、发布者查看提交列表与逐题结果、排名。
- 知识探索、课程问答、课后作业、实验报告、学习反馈，以及资源管理、评分复核、学情统计保留原有待接入页面。未伪造课程资源、成绩或AI回复。
- 练习接口说明见 [practice API](docs/practice-api.md)，操作与验证步骤见 [前端开发说明](frontend/README.md)。本轮前端已通过类型检查和构建，真实业务环境联调待用户验证。

## 构建

```powershell
cd frontend
npm run build
```

包含TypeScript/Vue类型检查，产物位于 `frontend/dist/`。按用户要求，已移除旧测试源码、测试依赖及旧静态前端，不建立新的测试套件。

### 知识图谱课件预览

将 PPTX 文件放入项目根目录 `data/course-ppt/`。`cskg.course_chunks.source_file` 填文件名（可不带 `.pptx`），例如 `第1章 计算与计算思维`；文件名需要与磁盘上的 PPTX 文件名对应。点击知识点时，按 `knowledge_point_id` 查询所有来源文件和 `page`，再按 `source_file` 聚合；每个文件分别显示其关联页码。`page` 使用从 1 开始的幻灯片编号。课件文件为本地教学资源，不会提交到 Git。

如服务从其他目录启动，可通过 `COURSE_PPT_DIRECTORY` 指定课件目录。
