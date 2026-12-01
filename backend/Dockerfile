# 后端镜像：多阶段构建，构建阶段用 Maven，运行阶段只带 JRE
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build

# 先只拷 pom 预热依赖，源码变动时可复用这一层缓存
COPY pom.xml ./
RUN mvn -B -q dependency:go-offline || true

COPY src ./src
RUN mvn -B -q package -DskipTests

FROM eclipse-temurin:17-jre
WORKDIR /app

ENV TZ=Asia/Shanghai \
    APP_ENV=prod \
    SERVER_PORT=8000 \
    JAVA_OPTS="-Duser.timezone=Asia/Shanghai -Dfile.encoding=UTF-8"

COPY --from=build /build/target/platform-admin-java-1.0.0.jar /app/app.jar

# 日志与 SQLite 数据都落在挂载目录，容器重建不丢
RUN mkdir -p /app/logs /app/data
VOLUME ["/app/logs", "/app/data"]

EXPOSE 8000
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar --spring.profiles.active=${APP_ENV} --server.port=${SERVER_PORT}"]
