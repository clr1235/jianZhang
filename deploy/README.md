# 第 05 步 · 同源部署试验

当前仅在本机用模拟账号验证。没有创建云资源。云端试验、国内访问体验与真实业务上线均未验收。

## 本地复验

从仓库根目录执行 `./scripts/check.sh --deployment`。脚本检查并构建前端，再由 Maven 的 deployment 配置将 dist 打包到 `backend/target/jianzhang.jar`。Spring Boot 同时提供首页、静态资源和 API。普通 `./scripts/check.sh` 保持分端开发流程。

`DeploymentIT` 用临时 PostgreSQL 18 实例和独立子进程启动 JAR。它清空子进程继承的环境，只注入本次测试所需的值。在临时库中断开客户端连接，检查重连后仍能读取已登录身份，再重启应用，检查账号、审计记录和原会话。测试结束后实例自动关闭。不要对共享数据库执行断线试验。

| 本机实测 | 第一轮 | 第二轮 |
| --- | ---: | ---: |
| 首次启动到首页可用 | 5.970 秒 | 5.071 秒 |
| 应用重启到首页可用 | 5.763 秒 | 5.092 秒 |
| 首次登录后 RSS | 183344 KiB | 176224 KiB |
| 重启后退出时 RSS | 175732 KiB | 178160 KiB |
| 强制断线到重试成功 | 244 毫秒 | 252 毫秒 |

本机为 macOS x86_64，JDK 25，PostgreSQL 18.7。两轮均限制最大堆 192 MiB，使用 Serial GC，JVM 按一个处理器调度。测量从启动应用进程开始，不含镜像拉取和外部数据库唤醒。第二轮额外请求了 /index.html。RSS 是应用进程采样值，不代表峰值或容器总内存。断线后首个请求失败，测试每隔 200 毫秒重试读取状态。未自动重放写入请求。Chrome 通过同一端口验证初始化、登录、刷新、改密、退出和旧链接拦截。

## 镜像

- 无 Docker 引擎时，运行 `./scripts/image.sh` 进行完整验证，随后 Jib 3.5.4 将同一 JAR 和固定摘要的 Linux amd64 Java 25 运行时组装到 `deploy/target/jib-image.tar`。可在有 Docker 的主机执行 `docker load -i deploy/target/jib-image.tar`。
- 有 Docker 引擎时，可从仓库根目录执行 `docker build -t jianzhang:trial .`。Render 使用这个多阶段 Dockerfile 从源码构建。两种路径应保持基础镜像摘要、启动参数和非特权用户一致。当前机器没有 Docker 引擎，未验证 Dockerfile 构建和 Linux 容器启动。
- 运行示例为 `docker run --rm --env-file .env.trial -p 127.0.0.1:18083:18083 jianzhang:trial`。使用容器可访问的独立测试数据库地址。仅本地 HTTP 调试设置 JIANZHANG_COOKIE_SECURE=false。该命令不自动创建数据库。

## 新加坡部署配置（未执行）

1. 计划选用 [Neon 新加坡区域](https://neon.com/docs/introduction/regions) aws-ap-southeast-1 的独立 PostgreSQL 18 空测试库。先确认当前账号可免费使用。为 Flyway 和 HikariCP 使用直连端点，避免事务池切换导致连接级 search_path 丢失。
2. 用 [Render Blueprint](https://render.com/docs/blueprint-spec) 读取根目录 render.yaml。目标为 singapore 区域、免费 Docker Web Service，关闭自动部署。若免费资源不足或需要付费，停止试验。配置已按 [官方 JSON Schema](https://render.com/schema/render.yaml.json) 本地校验，资源配额及平台接受情况仍需实际验证。
3. 通过平台安全变量注入 JIANZHANG_DB_URL、JIANZHANG_DB_USER、JIANZHANG_DB_PASSWORD 和 JIANZHANG_SETUP_SECRET。URL 格式为 `jdbc:postgresql://<直连主机名>:5432/<测试库>?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory`。使用 JVM 信任库验证证书，连接异常时检查端点和证书链。密码、初始化密钥不写入 URL、镜像或仓库。通过 HTTPS 初始化模拟管理员后移除初始化密钥。
4. [Render 的 PORT](https://render.com/docs/web-services) 优先于默认端口 18083。保留 Secure Cookie。静态健康检查 /index.html 验证应用可响应，不检查数据库。另行用登录流程验证数据库。
5. 记录部署、[免费服务休眠](https://render.com/docs/free)后首访、数据库唤醒、3 至 5 人操作时的延时及内存峰值。在国内实际网络分别测试首屏与登录，重启服务复核模拟用户和审计。试验结束后确认测试资源处置。当前未测量以上云端指标，不据此推断可长期免费运行。
