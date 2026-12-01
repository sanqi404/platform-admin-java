# 前端镜像：Node 构建出静态资源，再交给 nginx 托管并反向代理 /api 到后端
FROM node:20-alpine AS build
WORKDIR /build

# 先装依赖，源码改动时复用依赖层
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund

COPY . .
RUN npm run build

FROM nginx:1.27-alpine
ENV TZ=Asia/Shanghai
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /build/dist /usr/share/nginx/html
EXPOSE 80
