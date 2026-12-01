#!/usr/bin/env bash
# 启动脚本：按环境选择配置文件（application-<env>.yml）
# 用法：
#   ./run.sh                  # dev 环境，默认端口 8010
#   ./run.sh prod             # 生产环境，默认端口 8000
#   ./run.sh dev 8020         # 指定端口
#   ENC_KEY=xxx ./run.sh prod # 配置中使用了 ENC(...) 密文时传主密钥
# 脚本只用 JAVA_HOME 或 PATH 里已有的 Java，不代为安装任何依赖。
set -e
cd "$(dirname "$0")"

APP_ENV="${1:-${APP_PROFILE:-dev}}"
JAR="target/platform-admin-java-1.0.0.jar"
CLASSES="target/classes"
LIB="target/lib"

# Java 检测：JAVA_HOME 优先，其次 PATH
if [ -n "${JAVA_HOME:-}" ] && [ -x "${JAVA_HOME}/bin/java" ]; then
  JAVA_BIN="${JAVA_HOME}/bin/java"
elif command -v java >/dev/null 2>&1; then
  JAVA_BIN="$(command -v java)"
else
  echo "未检测到 Java 环境：JAVA_HOME 未设置，PATH 中也没有 java 命令。" >&2
  echo "请安装 JDK 17 及以上版本，或把 JAVA_HOME 指向 JDK 目录后重试。" >&2
  exit 1
fi

JAVA_MAJOR="$("$JAVA_BIN" -version 2>&1 | sed -n 's/.*version "\([0-9][0-9]*\).*/\1/p' | head -1)"
if [ -z "$JAVA_MAJOR" ]; then
  echo "无法识别 Java 版本：$JAVA_BIN，请确认该命令可用后重试。" >&2
  exit 1
fi
if [ "$JAVA_MAJOR" -lt 17 ]; then
  echo "检测到 Java $JAVA_MAJOR（$JAVA_BIN），本项目需要 JDK 17 及以上。" >&2
  echo "请安装 JDK 17 或把 JAVA_HOME 指向 JDK 17 目录后重试。" >&2
  exit 1
fi

case "$APP_ENV" in
  dev)   DEFAULT_PORT=8010 ;;
  prod|test) DEFAULT_PORT=8000 ;;
  *) echo "未知环境：$APP_ENV（可选 dev / prod / test）" >&2; exit 2 ;;
esac
APP_PORT="${2:-${SERVER_PORT:-$DEFAULT_PORT}}"

CONF="src/main/resources/application-${APP_ENV}.yml"
if [ ! -f "$CONF" ]; then
  echo "缺少配置文件 $CONF" >&2
  exit 2
fi

# 优先用打好的 jar；没有 jar 时退回 target/classes + target/lib，便于只改了源码的机器直接起
if [ -f "$JAR" ]; then
  RUN_MODE="jar"
elif [ -d "$CLASSES" ] && [ -d "$LIB" ]; then
  RUN_MODE="classes"
elif command -v mvn >/dev/null 2>&1; then
  echo "未找到 $JAR，检测到 mvn，先打包：mvn -B -q package -DskipTests"
  mvn -B -q package -DskipTests
  RUN_MODE="jar"
else
  echo "未找到 $JAR，也没有 $CLASSES + $LIB 可运行产物，且未检测到 mvn。" >&2
  echo "请在有 Maven 的机器上执行 mvn -B -q package -DskipTests，把 target/platform-admin-java-1.0.0.jar 拷到本目录；" >&2
  echo "或按 README「无 Maven 本机编译」一节用 javac 生成 target/classes 与 target/lib 后重试。" >&2
  exit 2
fi

# 生产环境必须显式提供 JWT 密钥，缺失直接退出，避免带着默认值上线
if [ "$APP_ENV" = "prod" ] && [ -z "${APP_SECRET_KEY:-}${ENC_KEY:-}" ]; then
  echo "生产环境需通过 APP_SECRET_KEY 或 ENC 密文（配 ENC_KEY）提供 app.secret-key" >&2
  exit 2
fi

JAVA_OPTS=(-Duser.timezone=Asia/Shanghai -Dfile.encoding=UTF-8)
if [ -n "${ENC_KEY:-}" ]; then
  JAVA_OPTS+=("-Dapp.enc.key=${ENC_KEY}")
fi

echo "Java 路径: $JAVA_BIN  版本: $JAVA_MAJOR"
echo "启动环境：$APP_ENV    配置文件：application-${APP_ENV}.yml    端口：$APP_PORT    方式：$RUN_MODE"
if [ "$RUN_MODE" = "jar" ]; then
  exec "$JAVA_BIN" "${JAVA_OPTS[@]}" -jar "$JAR" \
    --spring.profiles.active="$APP_ENV" \
    --server.port="$APP_PORT"
else
  exec "$JAVA_BIN" "${JAVA_OPTS[@]}" -cp "$CLASSES:$LIB/*" com.platform.admin.PlatformAdminApplication \
    --spring.profiles.active="$APP_ENV" \
    --server.port="$APP_PORT"
fi
