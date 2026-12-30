# 简账 · jianZhang

面向亚马逊卖家的订单与收支管理系统。第 01 步仅包含工程骨架和构建检查。前端打开后为空白页，后端完成 Spring 上下文初始化后正常退出。当前没有 HTTP 接口，也无需数据库。

## 工程与版本

`jianZhang/` 是唯一的 Git 根目录。前后端共用分支和提交历史。

| 目录 | 工具链 | 主要依赖 |
| --- | --- | --- |
| frontend/ | Node.js 24.24.0、pnpm 10.8.0 | Vue 3.5.48、TypeScript 6.0.3、Vite 8.4.6、Element Plus 2.14.10 |
| backend/ | JDK 25、Maven Wrapper 3.3.4、Maven 3.10.3 | Spring Boot 4.1.4 |

## 从仓库根目录验证

准备 Node.js 24、pnpm 10.8.0 和 JDK 25，将 JAVA_HOME 指向 JDK 根目录。首次构建需要联网下载依赖，Maven 由 Wrapper 下载并校验 SHA-256。

```sh
./scripts/check.sh
```

脚本依次安装锁定的前端依赖、检查并构建前端、验证后端和启动 JAR。脚本优先使用本机已有的 `.tools/node` 与 `.tools/zulu/Contents/Home`，这些目录不纳入版本控制。手动执行下列命令时，请在当前终端配置对应的 PATH 和 JAVA_HOME。

### 前端

在 `frontend/` 下执行 `pnpm install --frozen-lockfile`，然后按需运行以下命令。

| 命令 | 用途 |
| --- | --- |
| `pnpm dev` | 启动 Vite 开发服务器 |
| `pnpm check` | 依次执行 Prettier 检查、ESLint、类型检查和生产构建 |
| `pnpm lint` / `pnpm typecheck` | 单独检查代码规范或类型 |
| `pnpm format` | 自动格式化文件 |

### 后端

在 `backend/` 下执行以下命令。Windows 使用 `mvnw.cmd`。

| 命令 | 用途 |
| --- | --- |
| `./mvnw clean verify` | 清理、构建并执行 Spotless 和 Checkstyle 检查 |
| `./mvnw spotless:apply` | 自动格式化 Java 代码 |
| `java -jar target/jianzhang-backend-*.jar` | 在 POSIX 终端启动已打包的应用 |

## 变更约定

遵循根目录的 `.editorconfig` 和 [开发规范](CONTRIBUTING.md)。前端依赖使用精确版本，变更时同步提交 package.json 与 pnpm-lock.yaml。后端依赖和插件版本由 pom.xml 及其父 POM 管理。升级工具链时同步更新版本声明、本说明和相应校验配置，并重新运行完整检查。
