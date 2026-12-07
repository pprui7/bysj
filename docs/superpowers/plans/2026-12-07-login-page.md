# 登录验证页面 Implementation Plan

**Goal:** 在现有认证服务上增加可直接操作的同源登录验证页面。

**Architecture:** Spring Boot托管静态HTML/CSS/JS。浏览器通过现有认证API管理内存access和HttpOnly refresh Cookie。

**Tech Stack:** Java 21、Spring Boot 4.0.10、原生HTML/CSS/JavaScript。

**Spec:** `docs/superpowers/specs/2026-12-07-login-page-design.md`

## Global Constraints

- 保留当前Redis轮换认证接口；不新增生产账号、前端框架或构建依赖。
- 工作区现有改动保留；不提交Git。
- access仅存内存；每次POST前获取CSRF；失败不伪装为成功。

## 执行步骤

- [x] 在AuthIntegrationTests加入匿名访问页面与静态资源、保护API的测试，运行并确认当前401导致失败。
- [x] 在SecurityConfig中仅放行指定静态页面的GET/HEAD。
- [x] 创建static/index.html、static/css/login.css、static/js/login.js，实现设计中的界面及认证流程。
- [x] 运行完整Maven测试和打包，检查JavaScript语法。
- [x] 使用隔离测试环境启动服务并通过浏览器验证登录、错误密码、师生角色、刷新恢复和退出。
- [x] 更新auth-usage.md及PROJECT_MEMORY.md，记录启动入口和实际验证结果。
