#!/usr/bin/env bash
# 生成配置密文：ENC(...)，用于 application-*.yml 中的敏感项
# 用法：
#   ./enc.sh '主密钥'                # 交互式输入明文
#   ./enc.sh '主密钥' '明文内容'      # 直接给明文
# 主密钥与启动时的 -Dapp.enc.key / APP_ENC_KEY 必须一致
set -e
cd "$(dirname "$0")"
[ -d target/classes ] || { echo "缺少 target/classes，先执行 mvn -q compile"; exit 2; }
exec "${JAVA_HOME:-/opt/homebrew/opt/openjdk@17}/bin/java" \
  -cp target/classes com.platform.admin.config.encrypt.EncTool "$@"
