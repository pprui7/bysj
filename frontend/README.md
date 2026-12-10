# 知序前端

Vue 3 + TypeScript + Vite 6 + Pinia + Vue Router。面向整个教学平台的独立前端，目录与 `auth/` 同级。

## 开发与构建

```powershell
cd frontend
npm install
npm run dev
npm run typecheck
npm run build
```

- 开发地址：http://localhost:5173/；端口被占用时直接报错，不自动切换。
- `npm run preview` 用于检查生产静态构建，端口4173。它不是生产API反向代理，完整认证需按下述部署代理配置。
- 需要Node 20.18+。锁文件随代码保存，后续可用 `npm ci` 安装锁定版本。
- 可将 `.env.example` 复制为 `.env.local` 修改代理目标。环境变量变更后重启Vite。

## 目录职责

```text
src/
├── api/
│   ├── http.ts            R响应、错误、超时、取消、401重试、FormData/下载
│   ├── auth.ts            现有认证接口与响应校验
│   ├── endpoints.ts       端点集中配置，未实现端点留空
│   ├── practice.ts        题库、练习发布/查询、提交/结果、排名
│   └── platform.ts        待接入课程列表和问答DTO适配
├── config/modules.ts     导航、模块说明、角色可见性
├── stores/               认证状态与全局提示
├── router/               懒加载路由、登录与角色守卫
├── layouts/              桌面侧栏与移动导航
├── components/practice/  题目、分页、排名、结果等公共组件
├── composables/          可取消请求与旧响应隔离
├── views/student/        学生首页、练习作答、题库自学
├── views/teacher/        教师首页、发布/管理练习、提交详情、题库浏览
├── styles/               响应式样式
└── types/                视图消费的业务类型
```

## 已有接口

统一成功响应为 `{ "code": "200", "message": "操作成功", "data": ... }`；请求层同时兼容数字200及0成功码。HTTP错误或非成功业务码都会抛出 `ApiError`，不会误把字符串 `"401"` 当成成功。

| 接口 | 请求 | data |
| --- | --- | --- |
| POST /auth/login | JSON `{username,password}` | `{accessToken}`，Refresh通过Cookie下发 |
| POST /auth/refresh | 浏览器携带Cookie，无JSON令牌 | `{accessToken}` |
| GET /auth/info | Bearer Access | `{id,username,realName,role}` |
| POST /auth/logout | Bearer Access + Cookie | null |

Access只保存在Pinia内存，不写localStorage/sessionStorage。前端无法读取Refresh Cookie，使用 `credentials: include` 由浏览器携带。启动时恢复登录，401只刷新并重试一次；网络错误与503不会直接清空正常登录状态。认证真正失效时回到登录页，并保留站内返回地址。

每个标签页使用独立的随机标识，保存在该标签页的sessionStorage中；新标签页没有标识时直接显示登录页。已有标签页刷新页面时带标识恢复自己的登录。后端按标识选择不同名称的HttpOnly Refresh Cookie，支持同一浏览器的教师和学生标签页同时登录。复制标签页时，前端通过BroadcastChannel检测仍在使用的标识并清除复制页的标识；复制页进入登录页。同页刷新合并为一个Promise，Web Locks按标签页标识串行处理认证请求。退出只清除当前标签页会话。

登录、刷新和退出接口都带 `X-Tab-Session: <UUID>` 请求头，普通业务接口仍只使用Bearer Access。Cookie名为 `refreshToken_<不含连字符的UUID>`，路径 `/auth`、HttpOnly、SameSite=Lax、有效期7天。升级后旧版固定名称的Refresh Cookie不会用于恢复登录，原有页面需要重新登录。浏览器关闭的标签页可能留下对应Cookie，至多保留7天。

当前后端CSRF关闭，未实现 `/auth/csrf`。可选 `VITE_CSRF_ENDPOINT` 仅在后端实现 `R<{headerName,token}>` 后配置；配置后每次非GET/HEAD/OPTIONS请求前获取新CSRF头。此设置本身不会为后端启用CSRF防护。

前端角色守卫仅改善导航体验，后端必须独立检查权限，不能依赖隐藏菜单。

## 练习模块与师生页面

登录后按 `/auth/info` 返回的角色分流：学生进入 `/student`，教师进入 `/teacher`。共用登录页和外壳组件，两端有独立首页、菜单和练习页面；直接访问对方角色页面进入403页。有效的同角色站内回跳仍保留。访问 `/` 自动选择角色首页，历史 `/practice` 入口也按角色跳转。

| 角色 | 页面 | 功能 |
| --- | --- | --- |
| 学生 | `/student/practices` | 练习分页、提交/截止状态与已有得分 |
| 学生 | `/student/practices/:id` | 题目、一次提交、本人结果、错题筛选、排名 |
| 学生 | `/student/exercises` | 章节筛选、按ID查询、可主动开启参考答案 |
| 教师 | `/teacher/practices` | 全部已发布练习，标注本人发布 |
| 教师 | `/teacher/practices/new` | 按章与节选题、整章全选、逐题取消、个别题改分、截止时间 |
| 教师 | `/teacher/practices/:id` | 题目与分值（每页5题）、排名；发布教师可看结果统计并从排名查看提交详情 |
| 教师 | `/teacher/practices/:id/submissions/:submissionId` | 结果总览、按章节分组的做题详情 |
| 教师 | `/teaching/questions` | 题库章节筛选、按ID查询、参考答案 |

领域请求封装位于 `api/practice.ts`，类型位于 `types/practice.ts`，对接 [后端接口文档](../docs/practice-api.md) 中三个Controller的练习接口。分页使用后端 `records/current/size/total`，请求页码仍为 `page`。请求复用现有R响应、Bearer、Cookie、401刷新、超时与取消机制。

- 发布页勾选章节时默认全选该章题目，可按节筛选、整节或整章选择，并逐题取消发布。请求明确发送选中的 `exerciseIds`；默认每题1分，自定义分值仅发送 `{exerciseId, score}`，分值恢复1时不发送覆盖项。不合格题目由服务端校验并显示返回信息。截止时间按当前设备时区输入，以含时区的ISO时间提交。
- 教师在“练习管理 → 插入题目”可以逐题录入，也可以下载 CSV 模板后导入 CSV/XLSX/XLS 文件。文件前三列可使用章、节、知识点的名称或对应 ID，表头为 `章,节,知识点,题目,A,B,C,D,正确答案`；每次最多500题、5MB。服务端逐行校验，失败时整份不写入并返回行号。
- 学生提交发送 `{practiceQuestionId, answer}`，与改分使用的题库ID区分；未答发送null，前端不自行判分。提交前显示未答题数及一次提交确认，重复点击禁用。提交后的章节正确率、未答数、教师统计百分比与排名均由后端计算。
- 提交超时、网络失败、409或服务端异常后先查询 `/submissions/me`；结果确认失败时禁用再次提交并提供查询按钮。发布没有幂等接口，结果不确定时要求先查看列表再明确重试。
- 当前作答只保留在页面内存，刷新、离开会丢失；离开有确认。成功提交后从后端读取，重新打开可查看。账号退出/变化时不阻拦登录跳转，旧页面卸载并取消请求。
- 题目内容读取当前题库，提交结果中的 `correctAnswer` 为提交时保存的答案；得分和正误也以保存结果为准，不在前端重算。学生可以在题库自学中按已确认业务规则主动查询答案。

### 手动查看流程

1. 后端运行于8000、前端运行于5173，使用现有教师账号登录，确认进入教师首页且菜单为教学管理。
2. 在“题目管理”按章节和题库ID查题；在“发布练习”点击选择章节，预览并为个别题改分。确认后发布，再检查题数、满分、截止时间。此操作会写入业务数据。
3. 使用学生账号登录，确认进入学生首页；进入练习选答，检查提交确认、得分、逐题结果、错题筛选和排名。正式提交会占用该学生的一次提交机会。
4. 重新打开已提交练习，检查自动显示结果；另开页面尝试重复提交时应显示后端提示并查询已有结果。检查截止练习不可提交。
5. 发布教师查看提交列表与详情；其他教师应只能查看题目和排名。分别直接访问另一角色URL，检查403及返回首页。
6. 检查分页、空章节、不存在ID、网络失败重试，以及窄屏菜单、题目选项和表单布局。

本轮验证为类型检查、生产构建和不连接后端的一次性角色路由检查；没有执行真实业务接口联调或浏览器视觉验证，没有新增测试套件、账号或业务数据。

## 接入后续业务接口

学生导航中的“我的错题”展示本人已提交练习里的错误或未答题目。支持章、节、知识点筛选，按错误次数或知识点排序，每页 10 题；来源练习显示名称和提交日期。页面调用 `GET /api/wrong-questions/filters` 与 `GET /api/wrong-questions`，需要运行中的 practice 后端。

“题库自学”页可输入练习题目，按章、节和单题勾选题目生成私人练习，并查看本人生成的练习列表。生成接口为 `POST /api/practices/self-study`，提交 `title`、`chapterNos` 和 `exerciseIds`；教师发布列表与学生课程练习列表只显示类型 1，私人练习列表使用 `GET /api/practices?type=0`。学生端不再提供单独的题库浏览与按 ID 查题界面。

**先在 `api/endpoints.ts` 配置已存在的路径。** 留空模块不会请求后端、不显示虚构数据。路径以 `/` 开头，默认相对当前站点。`VITE_API_BASE_URL` 可设置统一网关前缀或跨源地址；跨源部署还需要后端设置凭证CORS与Cookie，推荐同源部署。

例如后端实现资源列表后，可配置 `endpoints.modules.knowledge = '/api/knowledge/resources'`。这个路径是扩展示例，并非当前已实现的后端接口。

列表默认提交 `{page: 1, size: 12, q: ''}`，分页从1开始。`platform.ts` 支持以下 `data` 结构，并校验条目的id/title：

```ts
type ResourceItem = {
  id: string | number
  title: string
  description?: string
  chapter?: string
  status?: string
  updatedAt?: string
}
// data 支持 ResourceItem[]，或：
type Page = { items: ResourceItem[]; total: number }
// 也适配 {records,total} 和 {content,totalElements}。
```

这是前端约定，不代表已确认的后端字段。如果后端使用从0开始的页码或不同DTO，在领域API文件中映射查询与响应，页面无需解析R。新增模块在 `config/modules.ts` 注册，通用列表页自动形成路由。需要知识图谱、答题、上传复核等专用交互时，增加独立视图并替换对应路由。

课程问答的可选约定：配置 `endpoints.ask` 后，POST `{question, history: [{role,content}]}`，消费 `R<{answer,sources:[{title,location?,excerpt?}],insufficientEvidence?}>`。当前为完整JSON回复，不是SSE；若后续使用流式接口，应新增独立传输方法。缺少后端时不会生成演示回答。

请求层支持JSON、FormData、取消与二进制下载，可在新领域API中复用：

```ts
import { api } from './http'
const form = new FormData()
form.append('file', file)
// url来自已实现的上传接口；浏览器自动生成multipart边界。
const result = await api.post<YourResponse>(url, form, { timeout: 60_000 })
const download = await api.download(downloadUrl)
```

## 同源部署

部署 `dist/` 并将API转发到后端。history路由需要页面fallback，否则刷新深层页面会404。Nginx示例（TLS证书按部署环境配置）：

```nginx
server {
    listen 80;
    server_name example.local;
    root /srv/zhixu/dist;
    index index.html;
    location /auth/ {
        proxy_pass http://127.0.0.1:8000;
        proxy_set_header Host $host;
        proxy_set_header X-Forwarded-Proto $scheme;
    }
    location /api/ {
        proxy_pass http://127.0.0.1:8000;
        proxy_set_header Host $host;
        proxy_set_header X-Forwarded-Proto $scheme;
    }
    location / { try_files $uri $uri/ /index.html; }
}
```

开发代理保留 `/auth` 路径，匹配Refresh Cookie的Path。HTTP本地启动后端需设置 `--auth.cookie.secure=false`，HTTPS部署使用true。后端现有 `auth.cookie-secure` 与Controller读取的 `auth.cookie.secure` 不一致，以后者为准。

按用户要求移除测试代码，不附带测试脚本或模拟账号。使用类型检查、生产构建与浏览器检查验证前端；真实接口联调使用管理员提供的账号。
