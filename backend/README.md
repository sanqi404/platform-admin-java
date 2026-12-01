# platform-admin-java

仓库根目录下的 `backend/` 即本目录，下文命令若未特别说明，均在 `backend/` 内执行；前端在 `../frontend/`。

多租户 RBAC 管理后台后端，Spring Boot 3 + MyBatis-Plus 实现。提供登录鉴权、菜单与权限点、角色授权、用户、租户、登录日志与操作日志六块能力，自带 SQLite 单机数据文件，可切 MySQL 8.0 与 PostgreSQL 14。

默认端口 8010（开发）／8000（生产），接口前缀 `/api/v1`，响应体统一为 `{"code", "msg", "data"}`，字段名 snake_case。

## 能力一览

| 模块 | 内容 |
| --- | --- |
| 认证 | 账号密码登录，签发 access_token（默认 120 分钟）与 refresh_token（默认 7 天）；登出与改密后令牌进黑名单立即失效；连续登录失败 5 次锁定账号 15 分钟 |
| 权限 | 多角色权限并集、数据范围、菜单树三项由 `PermissionService` 聚合，结果按租户 + 用户缓存 180 秒 |
| 菜单与权限点 | 菜单树的增删改查、权限点字典查询，供前端渲染导航与授权界面 |
| 角色 | 角色 CRUD、角色菜单与权限点授权、自定义数据范围部门 |
| 用户 | 用户 CRUD、分页检索、状态启停、管理员重置他人密码 |
| 租户 | 平台级租户 CRUD，仅超级管理员可访问 |
| 审计 | 登录日志与操作日志的分页检索、单条删除、按时间点清理；写操作由过滤器自动落库 |
| 多方言 | `sql/` 下提供 sqlite、mysql、postgres 三套建表与种子脚本，与 `data/app.db` 结构一致 |

## 技术栈

| 项 | 版本／说明 |
| --- | --- |
| JDK | 17（编译与运行均验证于 openjdk 17.0.21） |
| Spring Boot | 3.2.11（spring-boot-starter-web、spring-boot-starter-validation） |
| ORM | MyBatis-Plus 3.5.7（`mybatis-plus-spring-boot3-starter`），分页插件 |
| 令牌 | JJWT 0.12.6（HS256） |
| 口令哈希 | spring-security-crypto 的 BCrypt |
| 数据库 | SQLite（`sqlite-jdbc` 3.45.3.0，默认）、MySQL（`mysql-connector-j`）、PostgreSQL（`postgresql`） |
| 缓存 | Lettuce 直连，未配置 Redis 时用进程内 `ConcurrentHashMap` 实现 |
| 配置加密 | 自带的 `ENC(...)` 占位符解密，主密钥来自 `-Dapp.enc.key` 或 `APP_ENC_KEY` |
| 构建 | Maven（`pom.xml`）；无 Maven 时可直接 `javac` 编译后用 `target/classes` 启动 |

## 快速启动

### 环境要求

- JDK 17：`java`、`javac` 需在 PATH 中，或把 `JAVA_HOME` 指向 JDK 目录。`run.sh` 不猜安装路径、也不代装 JDK，检测不到时提示「未检测到 Java 环境」并退出，版本低于 17 同样拦下
- 不需要本地安装数据库：默认数据文件为 `./data/app.db`，缺失时启动过程自动建表并写入种子数据
- 需要打包 jar 时才用 Maven；需要多实例共享缓存时才需要 Redis

### 方式一：已有 jar

```bash
./run.sh dev          # 开发环境，端口 8010
./run.sh prod         # 生产环境，端口 8000，需先提供 APP_SECRET_KEY
./run.sh dev 8020     # 指定端口
```

`run.sh` 优先运行 `target/platform-admin-java-1.0.0.jar`；没有 jar 时改用 `target/classes` + `target/lib` 启动；两者都缺且本机存在 `mvn` 时才执行 `mvn -B -q package -DskipTests` 生成 jar。三者都不具备时脚本报错退出并给出下一步做法，不会自行安装任何组件。

### 方式二：javac 编译到 target/classes（本机无 Maven）

前提：依赖 jar 与打包动作仍必须由一台有 Maven 的环境完成，javac 只负责「改完源码在本机快速验证」。顺序如下。

第一步，在有 Maven 的环境产出依赖（本机没装 Maven 时，用 Docker 起一个临时 Maven 容器即可）：

```bash
cd backend
docker run --rm -v "$PWD":/build -w /build maven:3.9-eclipse-temurin-17 \
  mvn -q -DskipTests dependency:copy-dependencies -DoutputDirectory=target/lib
```

只有编译需求时其实只需要 `lombok`：实体与 DTO 用了 `@Data`，把 `lombok-1.18.30.jar` 放进 `target/lib` 就能编过，其余依赖仅运行期需要。

第二步，在本机用 javac 重编译，再交给 `run.sh` 以 classes 模式启动：

```bash
cd backend
javac -encoding UTF-8 -nowarn -cp "target/lib/*" -d target/classes \
  $(find src/main/java -name "*.java")
cp -R src/main/resources/. target/classes/

./run.sh dev
```

javac 产出的是 94 个 class 文件，不是可分发的 jar。要出 jar 仍在有 Maven 的环境执行打包（同上一条 docker run，把 `dependency:copy-dependencies ...` 换成 `-DskipTests package`）：

```bash
mvn -B -q package -DskipTests     # 产出 target/platform-admin-java-1.0.0.jar
```

把生成的 jar 拷回 `backend/` 后，`run.sh` 会优先用 jar 启动。唯一编译告警是 `JwtService` 使用已过时 API，不影响运行。

### 方式三：直接指定配置启动

```bash
java -cp "target/classes:target/lib/*" com.platform.admin.PlatformAdminApplication \
  --spring.profiles.active=dev --server.port=8010
```

### 方式四：容器启动

`backend/Dockerfile` 为多阶段构建：`maven:3.9-eclipse-temurin-17` 编译打包，运行阶段只带 `eclipse-temurin:17-jre`。默认以 `prod` 配置、8000 端口启动，`/app/logs` 与 `/app/data` 声明为卷。

推荐直接用仓库根目录的 `docker-compose.yml`，它会把 MySQL、Redis、后端、前端一起拉起，并把数据映射到 `./deploy`：

```bash
cd ..                      # 回到仓库根目录
cp .env.example .env       # 填好 APP_SECRET_KEY
docker compose up -d --build
```

只单独构建后端镜像：

```bash
cd backend
docker build -t platform-admin/backend:1.0.0 .

docker run -d --name pa-backend -p 8000:8000 \
  -e APP_SECRET_KEY="$(openssl rand -base64 48)" \
  -e DB_URL='jdbc:mysql://host.docker.internal:3306/platform_admin' \
  -e DB_DRIVER=com.mysql.cj.jdbc.Driver \
  -e DB_USERNAME=platform -e DB_PASSWORD=platform@123456 \
  -e REDIS_URL=redis://host.docker.internal:6379/0 \
  -v "$PWD/../deploy/backend/logs:/app/logs" \
  platform-admin/backend:1.0.0
```

容器内做健康检查直接访问 `/health`（免鉴权、不写操作日志），返回 `{"code":0,"data":{"status":"UP","db":"mysql","cache":"redis"}}` 表示数据库与缓存后端都已就绪；`db` 为 `down` 说明库连不上，`cache` 为 `memory` 说明 `REDIS_URL` 未生效、已退回进程内缓存。

### 首次启动做了什么

`DataInitializer` 是 `ApplicationRunner`，启动时连库检查：`sys_user` 不存在则依次执行 `db/schema-sqlite.sql` 与 `db/seed-sqlite.sql`，日志打印 `数据库初始化完成，管理员账号：admin`；表已存在则跳过。自动建库只对 SQLite 生效，接 MySQL 或 PostgreSQL 时该步骤直接跳过，需先导入 `sql/` 下对应方言的脚本。

初始账号由配置决定：租户 `platform`、用户名 `admin`，口令取 `app.init-admin-password`；开发配置未注入时缺省为 `Admin@123456`，生产环境不加载 `application-dev.yml`，必须通过 `INIT_ADMIN_PASSWORD` 或 `ENC(...)` 提供。

覆盖仅发生在 SQLite 自动建库之后。MySQL 或 PostgreSQL 走 `sql/` 脚本导入时，`DataInitializer` 已提前返回，`app.init-admin-password` 不生效，口令固定为脚本中的 `Admin@123456`，导入后须先登录改密，或自行替换 `sys_user.password_hash`。

```bash
curl -s -X POST http://127.0.0.1:8010/api/v1/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"tenant_code":"platform","username":"admin","password":"Admin@123456"}'
```

返回 `data.access_token`、`data.refresh_token` 与 `data.user`；后续请求带 `Authorization: Bearer <access_token>`。

### 前端联调

前端源码位于仓库根目录 `frontend/`，开发服务端口 5273，开发配置的 CORS 白名单已包含 `http://localhost:5273` 与 `http://127.0.0.1:5273`（同时保留 Vite 默认 5173）。跨域白名单在 `application-dev.yml` 的 `app.cors-origins`，换端口时同步修改。

## 目录结构

```text
backend/
├── pom.xml                      # 依赖与 spring-boot-maven-plugin
├── run.sh                       # 按环境启动：jar 优先，其次 classes + lib
├── enc.sh                       # 生成 ENC(...) 密文的命令行工具
├── Dockerfile                   # 多阶段构建：Maven 打包 + JRE 运行
├── .dockerignore
├── data/app.db                  # SQLite 数据文件，首次启动生成
├── logs/                        # 生产环境日志输出（LOG_PATH，默认 ./logs）
├── sql/
│   ├── README.md                # 三套方言脚本的导入说明
│   ├── sqlite/01_schema.sql
│   ├── sqlite/02_seed.sql
│   ├── mysql/01_schema.sql
│   ├── mysql/02_seed.sql
│   ├── postgres/01_schema.sql
│   └── postgres/02_seed.sql
├── target/                      # 编译输出：classes、lib、可选 jar
└── src/main/
    ├── java/com/platform/admin/
    │   ├── PlatformAdminApplication.java
    │   ├── common/              # ApiResponse、分页、缓存后端、异常处理、@RequirePerm、@PlatformAdmin
    │   ├── config/              # AppProperties、CacheConfig、DataInitializer、MybatisPlusConfig、WebConfig
    │   ├── config/encrypt/      # ENC(...) 加解密与配置后处理
    │   ├── controller/          # Auth / Log / Menu / Role / Tenant / User 六个控制器
    │   ├── dto/                 # 各模块请求与响应对象
    │   ├── entity/              # 表实体
    │   ├── mapper/              # MyBatis-Plus Mapper（SQL 以内联注解与 Wrapper 为主，无 XML）
    │   ├── security/            # JwtService、AuthInterceptor、LoginContext、PasswordService、TokenStore
    │   ├── service/             # 业务实现，PermissionService 负责权限聚合
    │   └── web/AuditLogFilter.java
    └── resources/
        ├── application.yml      # 公共配置：端口、Jackson、MyBatis-Plus、令牌与登录策略
        ├── application-dev.yml  # 开发：SQLite、端口 8010、固定开发密钥与初始口令
        ├── application-prod.yml # 生产：端口 8000、敏感项外置注入、日志落文件
        ├── db/schema-sqlite.sql # 内置建表脚本（首次启动执行）
        ├── db/seed-sqlite.sql   # 内置种子数据
        └── logback-spring.xml
```

数据模型共 11 张表：`sys_tenant`、`sys_user`、`sys_role`、`sys_menu`、`sys_permission`、`sys_dept`、`sys_user_role`、`sys_role_menu`、`sys_role_permission`、`sys_login_log`、`sys_operation_log`。`sys_dept` 服务于数据范围，`sys_role_permission` 与 `sys_role_menu` 分别是权限点授权与菜单授权关系表。

## 权限模型

请求进入后由 `AuthInterceptor` 校验 JWT 与黑名单，取租户与用户标识，再调 `PermissionService.get(tenantId, userId)` 得到权限上下文；控制器方法上的 `@RequirePerm` 声明所需权限码，多个码之间为「或」关系，不满足返回 403。`TenantController` 另有 `@PlatformAdmin`，仅平台超级管理员可访问。

聚合规则四条：

1. 多角色权限取并集。
2. 任一角色的 `is_all_perm` 为真时，权限集合置为 `["*:*:*"]`，同时保留真实角色 code 供审计。
3. 数据范围取最宽的一条，即 `data_scope` 数值最小者。
4. 菜单取各角色菜单的并集；超级管理员或全权限者取全部启用菜单。

`data_scope` 取值与含义：

| 值 | 含义 |
| --- | --- |
| 1 | 全部数据 |
| 2 | 本部门 |
| 3 | 本部门及下级部门 |
| 4 | 仅本人 |
| 5 | 自定义部门（取该角色配置的部门集合） |

缓存键为 `t{tenantId}:u{userId}`，值为权限上下文的 JSON，TTL 取 `app.cache-ttl`（默认 180 秒）。授权变更按范围失效：角色或菜单变更时清除 `t{tenantId}:` 前缀，用户角色变更时清除 `:u{userId}` 后缀，改密与禁用用户时精确清除该用户键。

内置数据：租户 `platform`，角色 `super_admin` 与 `viewer`，用户 `admin`（`is_superuser=1`）。种子数据只含这两类角色与一个管理员账号，不含测试账号与历史日志。

## 接口

前缀 `/api/v1`。除登录、刷新与健康检查外均需 `Authorization: Bearer <token>`。「权限码」列写多个时，满足任一即可。

### 健康检查 `/health`

`GET /health`，免鉴权、不写操作日志，供容器探针与监控使用。

| 字段 | 含义 |
|---|---|
| `data.status` | 固定 `UP`，能返回即代表进程存活 |
| `data.db` | 实际连到的数据库产品名（`mysql` / `postgresql` / `sqlite`），连不上时为 `down` |
| `data.cache` | 缓存后端：`redis` 为外置缓存，`memory` 为未配 `redis-url` 的进程内降级实现 |

```bash
curl -s http://127.0.0.1:8010/health
# {"code":0,"msg":"ok","data":{"status":"UP","db":"sqlite","cache":"memory"}}
```

### 认证 `/auth`

| 方法 | 路径 | 权限码 | 说明 |
| --- | --- | --- | --- |
| POST | `/auth/login` | 免鉴权 | 参数 `tenant_code`、`username`、`password`，返回令牌与用户信息 |
| POST | `/auth/refresh` | 免鉴权 | 参数 `refresh_token`，返回新令牌对 |
| POST | `/auth/logout` | 登录即可 | 当前令牌进黑名单 |
| GET | `/auth/profile` | 登录即可 | 当前用户、角色、权限集合、菜单树 |
| PUT | `/auth/password` | 登录即可 | 参数 `old_password`、`new_password`，成功后当前令牌失效 |

### 用户 `/users`

| 方法 | 路径 | 权限码 | 说明 |
| --- | --- | --- | --- |
| GET | `/users` | `system:user:list` | 分页，支持 `page`、`page_size`、`keyword`、`status` |
| POST | `/users` | `system:user:create` | 新建用户 |
| PUT | `/users/{user_id}` | `system:user:update` | 修改用户资料、角色、状态 |
| DELETE | `/users/{user_id}` | `system:user:delete` | 删除用户 |
| PUT | `/users/{user_id}/password` | `system:user:resetPwd` | 管理员重置他人密码 |

### 角色 `/roles`

| 方法 | 路径 | 权限码 | 说明 |
| --- | --- | --- | --- |
| GET | `/roles` | `system:role:list` | 当前租户角色列表 |
| POST | `/roles` | `system:role:create` | 新建角色 |
| PUT | `/roles/{role_id}` | `system:role:update` | 修改角色与数据范围 |
| DELETE | `/roles/{role_id}` | `system:role:delete` | 删除角色，内置角色不可删 |
| GET | `/roles/{role_id}/grants` | `system:role:list`、`system:role:grant` | 已授权的菜单与权限点 |
| PUT | `/roles/{role_id}/grants` | `system:role:grant` | 覆写授权关系 |

### 菜单与权限点 `/menus`、`/permissions`

| 方法 | 路径 | 权限码 | 说明 |
| --- | --- | --- | --- |
| GET | `/permissions` | `system:role:list`、`system:role:grant` | 权限点字典，含所属菜单 |
| GET | `/menus/tree` | `system:menu:list`、`system:role:grant` | 菜单树 |
| GET | `/menus` | `system:menu:list`、`system:role:grant` | 菜单平铺列表 |
| POST | `/menus` | `system:menu:create` | 新建菜单 |
| PUT | `/menus/{menu_id}` | `system:menu:update` | 修改菜单 |
| DELETE | `/menus/{menu_id}` | `system:menu:delete` | 删除菜单 |

### 租户 `/tenants`

仅平台超级管理员可访问，数据不按租户隔离。

| 方法 | 路径 | 权限码 | 说明 |
| --- | --- | --- | --- |
| GET | `/tenants` | `system:tenant:list` | 分页，支持 `keyword` |
| POST | `/tenants` | `system:tenant:create` | 新建租户 |
| PUT | `/tenants/{tenant_id}` | `system:tenant:update` | 修改租户 |
| DELETE | `/tenants/{tenant_id}` | `system:tenant:delete` | 删除租户 |

### 日志 `/logs`

按当前租户隔离。写操作由 `AuditLogFilter` 自动记录：`POST`、`PUT`、`PATCH`、`DELETE` 以及路径含 `export` 的 `GET`，跳过 `/auth/login`、`/auth/logout`、`/auth/refresh`、`/health`。

| 方法 | 路径 | 权限码 | 说明 |
| --- | --- | --- | --- |
| GET | `/logs/login` | `system:loginlog:list` | 登录日志分页，支持 `username`、`status`、`login_type`、`ip`、`start_at`、`end_at` |
| GET | `/logs/operation` | `system:operlog:list` | 操作日志分页，支持 `username`、`module`、`action`、`success`、`keyword`、时间区间 |
| GET | `/logs/operation/{log_id}` | `system:operlog:list` | 操作日志详情，含请求参数与返回摘要 |
| DELETE | `/logs/login/{log_id}` | `system:loginlog:delete` | 删除单条登录日志 |
| DELETE | `/logs/operation/{log_id}` | `system:operlog:delete` | 删除单条操作日志 |
| POST | `/logs/login/clean` | `system:loginlog:delete` | 参数 `before`，清理该时间点之前的登录日志 |
| POST | `/logs/operation/clean` | `system:operlog:delete` | 参数 `before`，清理该时间点之前的操作日志 |

### 通用约定

- 成功返回 `code=0`、`msg="ok"`，业务码与 HTTP 状态一致：`401` 未登录或令牌失效、`403` 无权限、`404` 路径不存在、`405` 方法不支持、`422` 参数错误、`500` 服务器内部错误
- 分页参数为 `page`（从 1 起）与 `page_size`（上限 200），返回 `items`、`total`、`page`、`page_size`
- 时间参数接受 `yyyy-MM-dd HH:mm:ss` 与 ISO 格式，序列化统一为 `yyyy-MM-dd'T'HH:mm:ss`，时区 `Asia/Shanghai`

## 环境变量

生产配置 `application-prod.yml` 全部敏感项走外部注入，文件内不留明文。

| 变量 | 默认值 | 说明 |
| --- | --- | --- |
| `SERVER_PORT` | 8010（dev）／8000（prod） | 监听端口 |
| `APP_PROFILE` | `dev` | 激活配置，等同 `--spring.profiles.active` |
| `DB_URL` | `jdbc:sqlite:./data/app.db` | JDBC 连接串 |
| `DB_DRIVER` | `org.sqlite.JDBC` | MySQL 用 `com.mysql.cj.jdbc.Driver`，PostgreSQL 用 `org.postgresql.Driver` |
| `DB_USERNAME` / `DB_PASSWORD` | 空 | 非 SQLite 时必填 |
| `DB_POOL_SIZE` / `DB_POOL_MIN_IDLE` | 30 / 5 | 生产连接池大小 |
| `APP_SECRET_KEY` | 空（dev 有内置开发密钥） | JWT 签名密钥，prod 缺失时 `run.sh` 直接退出 |
| `REDIS_URL` | 空 | 形如 `redis://127.0.0.1:6379/0`，留空用进程内缓存 |
| `INIT_TENANT_CODE` | `platform` | 初始化租户编码 |
| `INIT_ADMIN_USERNAME` | `admin` | 初始管理员账号 |
| `INIT_ADMIN_PASSWORD` | 空（dev 缺省 `Admin@123456`） | 初始管理员口令 |
| `APP_ENC_KEY` / `-Dapp.enc.key` | 空 | 配置中出现 `ENC(...)` 时的主密钥 |
| `LOG_PATH` | `./logs` | 生产日志目录 |

生成密文：

```bash
./enc.sh '主密钥' '明文内容'
```

把输出填入配置对应项，启动时用 `ENC_KEY='主密钥' ./run.sh prod` 传入主密钥。`./enc.sh` 依赖 `target/classes`，需先完成一次编译。

其余可调项在 `application.yml` 的 `app` 段：`access-token-expire-minutes`（120）、`refresh-token-expire-days`（7）、`cache-ttl`（180 秒）、`token-blacklist-enabled`（true）、`password-min-length`（8）、`login-max-fail`（5）、`login-lock-minutes`（15）。

## 数据库与 SQL 脚本

`sql/` 提供三套方言的建表与种子脚本，结构按 `data/app.db` 实际导出：11 张表、9 个复合索引、唯一约束与外键级联。导入顺序为先 `01_schema.sql` 再 `02_seed.sql`，具体命令见 [sql/README.md](sql/README.md)。

切换数据库三步：

1. 导入对应方言脚本。
2. 设置 `DB_URL`、`DB_DRIVER`，非 SQLite 时补 `DB_USERNAME`、`DB_PASSWORD`。
3. 把 `MybatisPlusConfig` 中分页插件的 `DbType` 从 `SQLITE` 改为 `MYSQL` 或 `POSTGRESQL`。

`data/app.db` 是开发用的本地数据文件，含调试过程中产生的账号与日志；需要干净环境时删除该文件重建，或直接用 `sql/sqlite/` 脚本初始化一个新库。

## Redis 接入

未配置 `REDIS_URL` 时，缓存由进程内 `ConcurrentHashMap` 承担，只在单进程内有效；多实例部署必须接 Redis，否则各实例的权限缓存与令牌黑名单互不可见。

配置后启动日志会打印 `缓存后端：Redis（redis://...）`。Redis 未响应时，`CacheConfig` 捕获异常并改为进程内缓存，日志给出告警，服务不中断。客户端为 Lettuce 直连，`REDIS_URL` 支持 `redis://[:password@]host:port[/db]`。

键约定：

| 键 | 值 | TTL |
| --- | --- | --- |
| `t{tenantId}:u{userId}` | 权限上下文 JSON（角色、权限集合、数据范围、菜单） | `app.cache-ttl`，默认 180 秒 |
| `rbac:bl:{jti}` | 固定 `1`，命中即视为失效令牌 | 令牌剩余有效期 |
| `rbac:bl:sid:{sid}` | 固定 `1`，整会话失效（改密、重置口令时写入） | 令牌剩余有效期 |

排查权限不生效时先删对应 `t{tenantId}:u{userId}`；改密后仍能用旧令牌访问，检查 `token-blacklist-enabled` 是否被关掉。

## 许可与商用声明

本项目使用仓库根目录 [LICENSE](../LICENSE) 中的《非商业使用许可协议 v1.0》（Source-Available Non-Commercial License v1.0），作者 sanqi404。

- 允许个人学习、研究、内部非商业评估，以及在此基础上进行非商业用途的修改与分发，分发时保留版权声明与许可文本
- 未经书面授权，不得将本项目或其衍生作品用于任何商业目的，包括对外销售、SaaS 收费、商业产品内置、商业项目交付
- 商业授权、定制开发与二次开发咨询请联系作者
- 软件按现状提供，不附带任何明示或默示担保，使用风险由使用者自行承担
