# Vue 平台前端实施计划

日期：2026-12-08。依据：用户要求删除全部测试与旧前端，在项目根目录建立可扩展的 Vue 项目前端。用户要求先写代码，最后统一验证；本轮不创建测试文件。

## 目标与边界

- `frontend/` 与 `auth/` 同级，采用 Vue 3、TypeScript、Vite 6（兼容本机 Node 20.18）、Pinia、Vue Router。
- 已有认证接口接入真实后端，其他业务模块提供可导航的页面和明确空状态。未确认的接口地址留在集中的端点配置中，不向猜测的地址发送请求。
- 原测试源码、测试依赖、测试资料、旧静态页面和包含旧页面/测试的构建产物删除；不操作数据库中已存在的账号。
- Access 仅存内存，Refresh 由浏览器管理 HttpOnly Cookie。开发使用 Vite 同源代理；生产使用同源反向代理。

## 实施任务

1. 清理 `auth/src/test/`、`auth/src/main/resources/static/`、两个 Maven 文件的测试依赖、测试说明及演示 SQL、旧构建产物。移除 SecurityConfig 的旧页面放行项。
2. 建立 `frontend/package.json`、TypeScript/Vite 配置、入口、全局样式与 README。开发代理 `/auth` 与 `/api`，默认后端 `http://localhost:8000`。
3. `src/api/http.ts` 提供带超时/取消的 JSON、FormData、下载请求；识别字符串/数字 R.code；401 仅刷新重试一次。`src/stores/session.ts` 负责恢复、登录、退出、同页刷新合并和 Web Locks 协调。服务异常保留可重试状态。
4. `src/config/modules.ts` 集中定义模块及角色可见性；`src/api/endpoints.ts` 集中定义实际认证路径及未配置业务端点；`src/api/platform.ts` 将分页响应适配为视图模型。
5. `src/layouts/PlatformLayout.vue` 建立响应式导航；`src/views/` 提供登录、工作台、业务资源页、课程问答、账号、403/404。路由懒加载、登录守卫、教师角色守卫。
6. 编写接口扩展说明、部署代理示例和启动命令；更新项目记忆，标明已接入功能与未实现服务。
7. 完成代码后统一运行 `npm run build`（包含 vue-tsc），构建后端确认不再包含旧页面与测试；浏览器检查桌面/移动布局与导航，不调用业务数据库做自动测试。

## 后续接口接入

请求层与视图分离；新模块先在 `api/endpoints.ts` 配置路径，再在 `api/platform.ts` 或新的领域 API 文件适配 DTO。页面消费明确的 TypeScript 类型，不直接解析传输层响应。前端角色守卫仅用于体验，后端仍需独立鉴权。
