# 简账 · jianZhang

面向亚马逊卖家的订单与收支管理系统。第 02 步已接入 PostgreSQL 18 并建立接口约定。前端仍为空白页，后端启动后持续运行，当前没有业务表和业务接口。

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

脚本依次安装锁定的前端依赖、检查并构建前端、构建后端并执行数据库与接口测试。脚本优先使用本机已有的 `.tools/node` 与 `.tools/zulu/Contents/Home`，这些目录不纳入版本控制。手动执行下列命令时，请在当前终端配置对应的 PATH 和 JAVA_HOME。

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
| `./mvnw clean verify` | 清理、测试、构建并执行 Spotless 和 Checkstyle 检查 |
| `./mvnw spotless:apply` | 自动格式化 Java 代码 |
| `java -jar target/jianzhang-backend-*.jar` | 在 POSIX 终端启动已打包的应用 |

## 数据库与迁移

使用 MyBatis Starter 4.0.1、HikariCP、Flyway 12.4.0 和 PostgreSQL JDBC 42.7.15。启动 JAR 前准备独立的 PostgreSQL 18 空库，账号需要在该库创建 schema 和在 public 中维护迁移历史的权限。在启动进程中设置下列环境变量。

| 变量 | 示例或说明 |
| --- | --- |
| JIANZHANG_DB_URL | `jdbc:postgresql://127.0.0.1:5432/jianzhang_dev` |
| JIANZHANG_DB_USER | `jianzhang_dev` |
| JIANZHANG_DB_PASSWORD | 由本地环境或密码管理工具注入，不写入仓库 |

应用启动时自动执行 `backend/src/main/resources/db/migration/` 中的迁移。历史表位于 public。V001 创建 jianzhang，V002 在其中定义金额和汇率类型。后续只新增递增版本的迁移文件，先建被引用对象，再建外键。不要修改已执行的迁移。应用连接默认优先查找 jianzhang，迁移 SQL 显式写出 schema。

`./scripts/check.sh` 无需提供上述变量。JUnit 使用 Zonky 2.2.3 启动临时 PostgreSQL 18.7，自动分配端口，测试结束后关闭。请用普通用户执行，首次运行需要下载本机适用的数据库二进制包。接口探针只在测试源码中提供。

## 接口约定

- 前端类型见 `frontend/src/api/contracts.ts`。错误响应保留 HTTP 状态，返回稳定的 code 和可展示的 message。
- 分页参数使用 `@Valid @ModelAttribute PageQuery`。page 从 1 开始，size 默认 20，范围 1 至 100。结果包含 items、total、page、size。查询必须有稳定排序。
- Java 使用 BigDecimal，JSON 使用十进制字符串，禁止指数写法和 JSON 浮点数。金额使用 `@Digits(integer=15, fraction=4)`，汇率使用 `@Digits(integer=10, fraction=10)`，在请求对象上启用 @Valid，避免数据库隐式舍入。
- 日期使用 LocalDate，如 `2026-12-30`。时间点使用 Instant，输出 UTC，如 `2026-12-30T00:00:00Z`。

## 变更约定

遵循根目录的 `.editorconfig` 和 [开发规范](CONTRIBUTING.md)。前端依赖使用精确版本，变更时同步提交 package.json 与 pnpm-lock.yaml。后端依赖和插件版本由 pom.xml 及其父 POM 管理。升级工具链时同步更新版本声明、本说明和相应校验配置，并重新运行完整检查。
