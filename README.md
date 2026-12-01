# platform-admin-java

多租户 RBAC 管理后台，前后端同仓库：`backend/` 为 Spring Boot 3 服务，`frontend/` 为 Vue 3 管理界面。仓库克隆后按下面两步启动，不需要预装数据库。

| 目录 | 内容 | 端口 |
|---|---|---|
| `backend/` | Spring Boot 3.2.11 + MyBatis-Plus，默认 SQLite，可切 MySQL 8.0 / PostgreSQL 14 | 8010（dev）、8000（prod） |
| `frontend/` | Vue 3 + TypeScript + Element Plus + Vite，`/api` 代理到 8010 | 5273 |

## 环境要求

本地开发跑起来需要：

- JDK 17
- Node.js 20
- 不用安装数据库，后端首次启动自动建表并写入种子数据

只想整体跑起来（含 MySQL、Redis）则只需 Docker，见「三、Docker Compose 一键启动」。

## 启动

### 一、后端

克隆后仓库内没有编译产物，首次先取依赖并编译，两种方式选一种。

方式一，本机有 Maven：

```bash
cd backend
mvn -q -DskipTests package          # 产出 target/platform-admin-java-1.0.0.jar
./run.sh dev                        # 默认 8010
```

方式二，本机没有 Maven：依赖与 jar 由一台有 Maven 的环境产出，本机只负责编译运行。

先取依赖 jar（在本机用 Docker 起一个临时 Maven 容器即可，不需要本机装 Maven）：

```bash
cd backend
docker run --rm -v "$PWD":/build -w /build maven:3.9-eclipse-temurin-17 \
  mvn -q -DskipTests dependency:copy-dependencies -DoutputDirectory=target/lib
```

依赖就位后，改过源码可直接用 javac 重编译，再让 `run.sh` 以 classes 模式启动：

```bash
cd backend
javac -encoding UTF-8 -d target/classes -cp "target/lib/*" $(find src/main/java -name "*.java")
cp -R src/main/resources/. target/classes/
./run.sh dev
```

`javac` 只用于本机验证改动能跑，产不出可分发的 jar。需要 jar 时仍在有 Maven 的环境执行
`mvn -q -DskipTests package`（同上一条 docker run 命令，把 `dependency:copy-dependencies ...` 换成 `-DskipTests package`），
再把 `target/platform-admin-java-1.0.0.jar` 拷回 `backend/`，`run.sh` 会优先用 jar。

`run.sh` 只使用 `JAVA_HOME` 或 `PATH` 中已有的 Java，不代为安装：检测不到 JDK 时直接提示「未检测到 Java 环境」并退出，版本低于 17 也会拦下。用法：`./run.sh dev`（8010）、`./run.sh dev 8020`（指定端口）、`./run.sh prod`（8000，必须提供 `APP_SECRET_KEY` 或 `ENC_KEY`）。首次启动自动生成 `backend/data/app.db`，不需要手工导入 SQL（自动建库只对默认的 SQLite 生效；接 MySQL 或 PostgreSQL 时需先导入 `backend/sql/` 下对应方言的脚本，Compose 方式已自动完成这一步）。

### 二、前端

```bash
cd frontend
npm install
npm run dev
```

浏览器打开 `http://127.0.0.1:5273`，租户编码 `platform`，账号 `admin`，口令 `Admin@123456`，登录后请先改密。

前端把 `/api` 代理到 `http://127.0.0.1:8010`。后端换了端口时同步覆盖：

```bash
VITE_PORT=5273 VITE_API_TARGET=http://127.0.0.1:8020 npm run dev
```

### 三、Docker Compose 一键启动（前端 + 后端 + MySQL + Redis）

本机装好 Docker 后，在仓库根目录执行：

```bash
cp .env.example .env
openssl rand -base64 48          # 生成结果填进 .env 的 APP_SECRET_KEY（必填，缺失时后端不启动）
docker compose up -d --build
docker compose ps
```

| 服务 | 镜像 | 宿主机端口 | 容器内端口 |
|---|---|---|---|
| frontend | `platform-admin/frontend:1.0.0`（nginx） | 8080 | 80 |
| backend | `platform-admin/backend:1.0.0`（JDK 17） | 8000 | 8000 |
| mysql | `mysql:8.0` | 3306 | 3306 |
| redis | `redis:7-alpine` | 6379 | 6379 |

访问 `http://127.0.0.1:8080`，租户编码 `platform`，账号 `admin`，口令 `Admin@123456`，登录后请先改密。前端 nginx 把 `/api`、`/health` 反代到后端容器，浏览器侧是同源请求，不需要改 CORS 白名单。

关键数据落盘与可靠性保障：

| 数据 | 落盘位置 | 保障方式 |
|---|---|---|
| MySQL 库文件 | `./deploy/mysql/data` | 绑定挂载，容器重建/升级不丢；`--innodb-flush-log-at-trx-commit=1` + `--sync-binlog=1`；binlog 保留 7 天，可按时间点恢复 |
| Redis AOF | `./deploy/redis/data` | `appendonly yes` + `everysec`，重启最多丢 1 秒；token 黑名单与权限缓存重启后仍生效 |
| 后端日志 | `./deploy/backend/logs` | 绑定挂载，容器删除后日志仍在 |
| 建表与种子数据 | `backend/sql/mysql/01_schema.sql`、`02_seed.sql` | 数据目录为空时自动导入，之后不再重复执行 |

备份与恢复：

```bash
# 备份
docker compose exec -T mysql sh -c 'exec mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --single-transaction "$MYSQL_DATABASE"' > backup.sql
# 恢复
docker compose exec -T mysql sh -c 'exec mysql -uroot -p"$MYSQL_ROOT_PASSWORD" "$MYSQL_DATABASE"' < backup.sql
```

常用操作：

```bash
docker compose logs -f backend      # 跟踪后端日志
docker compose exec backend sh      # 进后端容器
curl http://127.0.0.1:8000/health   # 依赖探活，返回 db / cache 后端
docker compose down                 # 停止服务，保留 deploy/ 内数据
```

`deploy/` 与 `.env` 已加入 `.gitignore`。初始化脚本只在 `deploy/mysql/data` 为空时执行，改 SQL 脚本不会影响已有数据。

## 验证

```bash
curl -X POST http://127.0.0.1:8010/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"tenant_code":"platform","username":"admin","password":"Admin@123456"}'
```

返回 `{"code":0,...}` 与 `access_token` 即后端正常；前端能登录并加载出侧边栏菜单即全链路正常。

## 运行时可选配置

| 变量 | 作用 |
|---|---|
| `DB_URL` / `DB_DRIVER` | 切 MySQL 或 PostgreSQL，需先用 `backend/sql/` 下对应脚本建表 |
| `REDIS_URL` | 多实例共享权限缓存与令牌黑名单，留空用进程内实现 |
| `APP_SECRET_KEY` | 生产环境 JWT 签名密钥，缺失时 `run.sh prod` 直接退出 |

完整变量清单与接口说明见 `backend/README.md`。

## 文档

- `backend/README.md`：接口清单、构建方式、环境变量、三方言 SQL 导入、ENC 配置加密、Redis 缓存、目录结构
- `backend/sql/README.md`：sqlite / mysql / postgres 三套脚本的导入顺序与注意事项
- `frontend/README.md`：页面结构、权限指令、请求封装、代理配置
- `LICENSE`：非商业使用许可协议 v1.0
