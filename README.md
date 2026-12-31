# 简账 · jianZhang

面向亚马逊卖家的订单与收支管理系统。第 13 步已支持为销售 SKU 维护多个采购来源并审核成员建议。登录后进入工作台，管理员可从侧栏打开系统设置。[本地部署验证和云端配置](deploy/README.md)另见部署说明。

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
| `pnpm check` | 依次执行 Prettier 检查、ESLint、Vitest、类型检查和生产构建 |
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

## 首次设置管理员

1. 配置上面的数据库变量。为后端单独设置 `JIANZHANG_SETUP_SECRET`，使用密码管理器生成 32 至 256 个字符的随机密钥。不要将密钥放在前端变量、命令参数或仓库文件中。未配置有效密钥时禁止初始化。
2. 仅在本机 HTTP 调试时，设置 `JIANZHANG_COOKIE_SECURE=false` 和 `SERVER_ADDRESS=127.0.0.1`。HTTPS 环境保持 Secure 默认开启。启动后端 JAR，默认端口 18083。在 frontend 中执行 `pnpm dev` 并打开 Vite 输出的本地地址。Vite 将 /api 代理到本机 18083。若通过 PORT 或 SERVER_PORT 更换后端端口，同步修改开发代理。
3. 在空库的首次设置页输入密钥、登录名和 12 至 128 个字符的密码。应用会将登录名去除首尾空白并转为小写。成功后移除初始化环境变量，重启后端。只要库中已有账号就不能重复初始化。

V003 新增 app_user 和只追加的 audit_event，V005 补齐默认店铺与审计店铺外键。V004 按 Spring Session JDBC 的 PostgreSQL 结构建立会话表。密码使用带盐 PBKDF2 摘要。会话空闲 30 分钟过期，Cookie 使用 HttpOnly 和 SameSite=Lax。每次请求复核账号状态和授权版本，修改密码后所有旧会话在下一次访问时失效。

| 接口 | 行为 |
| --- | --- |
| GET /api/auth/state | 获取初始化状态、当前用户公开字段和 CSRF 令牌 |
| POST /api/auth/setup | 空库创建管理员，提交 secret、login、password |
| POST /api/auth/login | 提交 login、password，登录成功后更换会话 |
| POST /api/auth/password | 校验 current 并设置 replacement，仅限本人 |
| POST /api/auth/logout | 使当前会话失效 |

POST 请求通过 X-CSRF-TOKEN 传递最新令牌。登录、退出和改密后重新读取状态。审计记录涵盖初始化、登录、退出、改密和已知账号验证失败。未验证成功的登录尝试按系统事件记录，不归因于被尝试的账号。不要启用请求正文、SQL 参数或敏感请求头的日志。

## 后台主框架

前端使用 Vue Router 4.6.5 的哈希路由和 Pinia 3.0.4。登录页为 `#/login`，工作台为 `#/`，账号安全页为 `#/account`。访问页面前通过后端复核会话，未登录时返回登录页，无法获取状态时显示重试提示。切换账号后清空筛选范围。身份和令牌仅保留在前端内存中。

## 店铺与站点

1. 管理员在「系统设置 → 站点管理」添加站点。可以手动输入，也可以选择常用站点快速填写，再核对币种和业务时区。模板不会自动写入数据库。
2. 在「店铺管理」为每个店铺维护独立编码和名称，勾选开通站点。启用的店铺必须有一个已开通的默认站点，当前配送方式为 FBM。编码保存后固定，大小写视为相同。
3. 可指定个人默认店铺。再次登录或刷新时使用该店及其默认站点。顶部选择器只显示启用的店铺和已开通的有效站点。系统设置始终列出管理员可维护的全部资料。
4. 若站点仍被任何店铺开通，先在相关店铺取消开通。若它是唯一站点，先添加替代站点或在取消开通时停用店铺。停用店铺会清除相关用户的默认店铺偏好。取消开通只更新 store_site，重新开通沿用原编号。

V005 建立 store、marketplace 和 store_site。店铺资料、关联、个人默认项与审计在同一事务提交。编辑时校验 version，重复编码和过期修改返回 409。

| 接口 | 行为 |
| --- | --- |
| GET /api/catalog | 管理员读取全部维护资料。运营成员只读取已授权且启用的店铺及关联站点 |
| POST /api/settings/sites 或 /api/settings/sites/{id} | 管理员新增或编辑站点 |
| POST /api/settings/stores 或 /api/settings/stores/{id} | 管理员保存店铺、站点范围和默认项 |

在 frontend 目录运行 `pnpm test`，使用 Vitest 4.1.9 检查会话恢复、失效、重复提交和店铺站点联动。

## 用户与店铺授权

在「系统设置 → 用户管理」中选择「邀请成员」，填写姓名、登录名和角色。运营成员可以负责多家店铺，同一店铺可以分配给多人。新店仅管理员自动获得权限。管理员不能在此修改自己的角色或停用自己，以保留至少一个可用管理员。

- 对每位成员的每家店铺分别设置查看本人利润、导出本人订单、作废本人订单，三项默认关闭。权限配置不扩大订单归属范围。订单功能接入后仍需按当前授权和原始创建人校验，此步骤尚未实现订单操作。
- 将登录名和一次性邀请链接私下交给本人。链接使用当前站点地址，异地使用需要双方可访问的 HTTPS 地址。本地回环地址仅供本机测试。邀请有效期为 24 小时，重发、停用或待激活账号角色变更后，旧链接失效。重新启用未激活账号后需重发邀请。
- 激活页从 URL 片段读取令牌，通过 POST 提交并设置初始密码。V006 新增 user_invite 和 store_access。数据库只保存令牌摘要，使用与激活在同一事务内完成。不要记录邀请链接或请求正文。
- 保存授权后受影响的成员需重新登录。撤权保留原授权行，清空撤销的默认店铺并递增授权版本。其他成员不受影响。管理员可以在「授权记录」分页查看操作人、成员、时间和授权变更。
- 仅管理员可调用 `/api/settings/members` 下的管理接口。激活入口为 `POST /api/auth/activate`，需要 CSRF 令牌。编辑、重发和启停传入当前成员版本，遇到冲突先刷新列表。

`MemberTest` 在隔离 PostgreSQL 中覆盖邀请重发、过期、一次性激活、交叉授权、越权拒绝、撤权及停用。浏览器验收使用两个独立成员会话，验证撤销其中一人的单店授权后，原会话失效，另一人的访问不变。

## 手动汇率

管理员在「系统设置 → 汇率管理」维护 1 单位外币折合的人民币金额。站点按币种共用汇率，例如德国站和法国站共用 EUR。可预先添加其他币种。人民币固定为 1，无需建表记录。

- 业务日期默认使用上海当天。历史查询取生效日不晚于业务日期的最近一条。缺失时显示“待补”，不使用未来记录或零值替代。
- 新生效日期使用「保存新汇率」。同日录错时，从汇率历史中选择「更正」，保留原币种和生效日期，校验版本并记录审计。右侧生效日期与左侧查询日期可分别设置。
- V007 新增 fx_rate，以 currency 和 effective_on 联合唯一。汇率通过十进制字符串传输，整数和小数各最多 10 位。页面试算以 50 单位原币为例，折合人民币后四舍五入到分。
- 管理员接口为 GET /api/settings/rates、POST /api/settings/rates 和 GET /api/settings/rates/lookup?currency=EUR&date=2026-01-01。未匹配时查询返回 204。更正时传 version，日期重复或版本冲突返回 409。
- 后续业务模块按单据当地业务日期调用 RateService.resolve，缺失时允许待补。已取到的快照由单据保存，变更汇率不追溯重算。当前只验证独立快照，尚未接入订单。

## 常用资料与报价

管理员在「系统设置 → 常用资料」维护采购平台、中转仓和物流商。资料编码必填，同类中唯一，保存后固定。每类最多设一个默认项，停用时取消默认。中转仓可填写所在城市。

- 选择物流商后点击「添加线路」，填写目的站点、线路、每千克单价、每票固定费和生效日期。调价用「新增版本」保留旧价，录错用「编辑」更正。
- 按试算日期取每条线路当日或之前最近的版本。若该版本已停用，不回退到旧价。预估运费按计费重量乘单价再加固定费，四舍五入到人民币小数点后四位。试算不产生实际支出，尚未接入包裹。
- V008 新增 common_ref 和 freight_quote。管理员通过 `/api/settings/references` 查询和维护资料，通过其子路径 `/quotes` 维护报价。修改需带版本号，重复或并发冲突返回 409。
- 登录用户通过 GET `/api/references` 选用启用的公共资料。GET `/api/references/quotes` 查询可用线路，POST `/api/references/estimate` 返回报价及试算结果。成员仅可查询和试算已授权店铺的启用站点。

## 收付款账户

管理员可在「系统设置 → 收付款账户」按账户别名或尾号搜索。先建店铺，再添加账户。只填别名和可选四位尾号，勿录入完整账号和密码。同一币种内别名唯一，账户建立后币种固定。期初余额使用原币，最多四位小数，允许负值。当前不生成流水或计算实时余额。

- 每家店铺的回款、采购付款、物流付款和其他收支分别选择「不用」「可用」或「默认」。每个账户至少选择一项用途。同店、同币种、同用途最多一个默认账户。更换前先将原默认改为可用，停用账户也会释放所有默认位置。重新启用时需手动指定默认项。
- V009 新增 cash_account 和 account_use。账户与用途在同一事务内保存，通过组合外键保证币种一致，部分唯一索引阻止并发写入重复默认项。
- 管理员通过 GET 或 POST `/api/settings/accounts` 读取目录或新增账户，POST `/api/settings/accounts/{id}` 带 version 修改。重复默认、同币种重名或版本冲突返回 409。
- 登录用户通过 GET `/api/accounts/options?storeId=1&currency=CNY&purpose=PURCHASE` 查询可选项。用途代码为 PAYOUT、PURCHASE、FREIGHT、OTHER。只返回账户 ID、脱敏显示名和默认标记。未授权、店铺停用、账户停用或用途不匹配时不返回对应选项。

## 商品档案与销售 SKU

从侧栏「商品管理」进入。管理员先在顶部选择已开通的店铺和站点，再新增商品。每份档案至少保留一个销售 SKU，多个变体分别填写颜色、容量、型号等自定义属性，固定款可留空。编辑表单中的店铺和站点为档案归属，不随顶部筛选切换。已保存的变体只能停用，不能删除。

- V010 新增 product 和 product_sku。SKU 去除首尾空格后按店铺、站点区分大小写精确判重，停用后保留原码。属性以 JSON 对象保存。修改通过商品版本号校验，档案、变体和审计共同提交。
- GET `/api/products` 按 SKU 分页，可传 storeId、marketplaceId、keyword、mode、page 和 size。名称或 SKU 模糊搜索忽略大小写。可按待设置、固定款或按规格核对筛选。
- GET `/api/products/{id}` 返回同一档案可见的变体。GET `/api/products/lookup?storeId=1&marketplaceId=1&sku=CUP` 精确查询在用变体。范围外及未命中均返回空数组。成员仅能查询已授权、已开通且启用的店铺站点下的在用商品和变体。
- 管理员通过 POST `/api/settings/products` 新增，POST `/api/settings/products/{id}` 提交 version 和完整变体列表修改。SKU 重复、跨商品操作、开通范围或版本冲突返回 409。

### 核对规则与录单预览

管理员在商品编辑页选择核对方式，同一商品的多个 SKU 共用一套规则。商品和数量始终必核，不能取消。预览可切换 SKU，示例数量为 1 件，不创建订单。成员只能在已授权店铺查看在用商品的规则。

- 固定款（BASIC）仅核商品和数量。改为固定款保存时清空额外必核项，保留变体属性。
- 按规格核对（SPEC）至少勾选一个自定义属性。每个启用变体必须填写所有必核值，停用变体重新启用时也要补齐。例如桌布选尺寸，保温杯选颜色和容量，未选材质时预览不显示材质。
- V011 给 product 新增 required_attributes，按勾选顺序保存属性名。已有待设置（UNSET）档案保持原样，首次编辑保存时须明确选择核对方式。
- 商品读写接口增加 mode 和 requiredAttributes。提交 BASIC 时传空数组，SPEC 时传非空且不重复的属性名数组，不包含固定项“商品”和“数量”。核对规则与商品共用版本校验和审计，业务冲突返回 409。

### 采购对应关系

在「常用资料」启用采购平台后，从「商品管理」中点击销售 SKU 所在行的采购来源按钮。管理员可新增来源、审核建议、编辑、切换默认和停用。商品列表显示可用来源数，仅管理员可见待审核数。

- 一个来源绑定一个销售 SKU，记录平台、供应商、国内 SKU、链接、推荐规格、每采购包人民币参考价、每销售份件数和每采购包件数。两件装按单件采购时分别填 2 和 1。推荐规格和价格只作参考，不写入实际采购。
- 已确认来源的平台和供应商固定。换供应商请另建来源。别名记录销售属性、销售值及对应国内值，仅在本来源且销售值仍一致时返回。停用来源会释放默认位置，平台停用后成员无法选用其来源。
- V012 新增 purchase_mapping。以销售 SKU 行锁和部分唯一索引保证同一 SKU 最多一个默认来源。更新要带 version，冲突返回 409。
- GET `/api/skus/{sku}/sources` 中 sku 是变体 ID。成员仅能读取授权店铺已开通站点的在用变体和已确认可用来源。POST 子路径 `/suggestions` 只接收来源资料，始终创建待审核建议，不接受默认设置或别名。
- 管理员 POST `/api/settings/skus/{sku}/sources` 新增，POST 子路径 `/{id}` 编辑、确认建议或重新启用，POST `/{id}/disable?version=1` 停用。审核结果和来源变动记录审计。

## 接口约定

- 前端类型见 `frontend/src/api/contracts.ts`。错误响应保留 HTTP 状态，返回稳定的 code 和可展示的 message。
- 分页参数使用 `@Valid @ModelAttribute PageQuery`。page 从 1 开始，size 默认 20，范围 1 至 100。结果包含 items、total、page、size。查询必须有稳定排序。
- Java 使用 BigDecimal，JSON 使用十进制字符串，禁止指数写法和 JSON 浮点数。金额使用 `@Digits(integer=15, fraction=4)`，汇率使用 `@Digits(integer=10, fraction=10)`，在请求对象上启用 @Valid，避免数据库隐式舍入。
- 日期使用 LocalDate，如 `2026-12-30`。时间点使用 Instant，输出 UTC，如 `2026-12-30T00:00:00Z`。

## 变更约定

遵循根目录的 `.editorconfig` 和 [开发规范](CONTRIBUTING.md)。前端依赖使用精确版本，变更时同步提交 package.json 与 pnpm-lock.yaml。后端依赖和插件版本由 pom.xml 及其父 POM 管理。升级工具链时同步更新版本声明、本说明和相应校验配置，并重新运行完整检查。
