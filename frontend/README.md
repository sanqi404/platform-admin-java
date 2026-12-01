# platform-admin-frontend

Vue 3 + TypeScript + Element Plus + Vite，对接 `../backend` 的 `/api/v1` 接口。侧边栏菜单与权限点由后端 `menus/tree`、`auth/profile` 返回，前端按返回结果动态注册路由。

## 启动

```bash
npm install
npm run dev      # 默认 http://127.0.0.1:5273
```

后端未启动时登录会失败，先起 `../backend` 的 `./run.sh dev`。

| 脚本 | 作用 |
|---|---|
| `npm run dev` | 开发服务，端口 5273 |
| `npm run build` | 先 `vue-tsc --noEmit` 类型检查，再打包到 `dist/` |
| `npm run build:only` | 跳过类型检查直接打包 |
| `npm run preview` | 预览打包结果，端口 4173 |

## 端口与代理

`vite.config.ts` 中开发服务固定 `127.0.0.1:5273`（`strictPort`），`/api` 代理到 `http://127.0.0.1:8010`。两者都可用环境变量覆盖：

```bash
VITE_PORT=5280 VITE_API_TARGET=http://127.0.0.1:8020 npm run dev
```

改端口后要同步改后端 `application-dev.yml` 的 `app.cors-origins`，否则跨域被拒。

## 容器部署

`Dockerfile` 分两段：`node:20-alpine` 里 `npm ci` + `npm run build` 产出 `dist/`，再拷进 `nginx:1.27-alpine`。`nginx.conf` 托管静态资源、为 history 路由回落 `index.html`，并把 `/api/`、`/health` 反代到后端容器 `backend:8000`。

推荐用仓库根目录的 `docker-compose.yml`，前后端与 MySQL、Redis 一起起：

```bash
cd ..
cp .env.example .env       # 填好 APP_SECRET_KEY
docker compose up -d --build
# 浏览器打开 http://127.0.0.1:8080
```

只构建前端镜像：

```bash
docker build -t platform-admin/frontend:1.0.0 .
docker run -d --name pa-frontend -p 8080:80 platform-admin/frontend:1.0.0
```

注意：容器内走同源请求（页面与 `/api` 都打到 8080），不涉及跨域，不用改后端 `app.cors-origins`；但单独 `docker run` 时容器内没有 `backend` 这个主机名，`/api` 会 502，需要配合 compose 使用，或按实际后端地址改 `nginx.conf` 的 `proxy_pass`。

## 目录

```text
src/
├── api/index.ts              # 六个模块的接口封装
├── components/               # AppLayout 布局、SidebarItem 菜单递归、PasswordDialog 改密
├── config/app.ts             # 品牌名、logo 文字、登录后首页，换皮只改这里
├── directives/permission.ts  # v-perm、v-role 指令
├── router/index.ts           # 静态路由 + 登录后按菜单动态 addRoute
├── stores/user.ts            # 令牌、用户信息、权限点集合
├── stores/app.ts             # 侧边栏折叠等界面状态
├── styles/index.scss         # 全局样式
├── types/index.ts            # 接口返回类型
├── utils/request.ts          # axios 实例，统一带 Authorization 与 401/403 处理
└── views/
    ├── login/                # 登录页
    ├── dashboard/            # 首页
    ├── profile/              # 个人中心与改密
    ├── error/403.vue 404.vue
    └── system/
        ├── user/             # 用户管理
        ├── role/             # 角色与授权
        ├── menu/             # 菜单与权限点
        ├── tenant/           # 租户管理
        ├── login-log/        # 登录日志
        └── operation-log/    # 操作日志
```

## 权限控制

接口返回的权限点为 `模块:资源:动作` 形式，超管为 `*:*:*`。

```vue
<!-- 无权限时从 DOM 移除 -->
<el-button v-perm="'system:user:create'">新增</el-button>

<!-- 无权限时只隐藏，保留占位 -->
<el-button v-perm:show="'system:user:update'">编辑</el-button>

<!-- 数组为任一命中，加 .all 修饰符要求全部命中 -->
<el-button v-perm.all="['system:user:update', 'system:user:delete']">批量</el-button>

<!-- 按角色控制 -->
<el-tag v-role="['super_admin']">超管可见</el-tag>
<el-tag v-role:show="'viewer'">仅隐藏</el-tag>
```

路由跳转前由 `router/index.ts` 的 `beforeEach` 校验：无令牌跳登录，菜单未加载则先拉菜单并 `addRoute`，目标路径不在权限内跳 `/403` 并带上 `from` 与 `perm` 参数。

## 请求封装

`src/utils/request.ts` 一处处理：请求头带 `Bearer` 令牌，业务码非 0 抛错并提示；HTTP 401 清理登录态回登录页，403 提示无操作权限。响应体为 `{ code, msg, data }`，字段名 snake_case。
