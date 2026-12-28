# U8 接口网关（C# / .NET Framework 4.8 x86）

部署在 **U8 应用服务器**（或同网段 Windows 机器）上的独立接口网关，是协同平台唯一能碰 U8 的组件：
读走只读 SQL（源单/主数据/现存量），写经 **STA 线程池**调用 U8 CO/UBAPI 业务组件
（到货/拒收/采购入库/产成品入库），**绝不直写 U8 表**。
Java 侧对应 `HttpU8Client`（`mes.u8.mode=http` 时启用），契约三方对齐
（设计文档 §6 / `mes.sql` 接口配置种子 / 本网关），本次升级**未改路径与信封**。

架构参考商用网关（如 EFWebService）的公开形态，只学架构不抄代码：
net48 x86 单 exe 自宿主、STA 线程调度、ConvertVBDom 映射层、幂等防重、WatchDog 本地审计、Swagger。

> **当前状态：网关骨架升级完成，未联调真实 U8。**
> 本机已用 .NET SDK 交叉编译验证（net48/x86，PE32，0 警告 0 错误），但未在 Windows/U8 环境运行过；
> CO 写单默认关闭（`U8.CoEnabled=false`），真实模式回写明确返回 `501 NOT_IMPLEMENTED`，绝不假装成功。
> `U8.MockMode=true`（默认）时读返回演示数据、写返回 `MOCK-` 前缀模拟单号，信封 `code=MOCK` 明示，
> 用于在没有 U8 的环境验证 Java http 模式全链路。

## 为什么必须是 .NET Framework 4.8 + x86

不是偏好，是硬约束：

- U8 的 CO/UBAPI 组件是 **VB6 写的 32 位 COM 组件**，64 位进程根本加载不了；
  .NET 8 也不支持 COM 的 STA 套间与 VB6 DOM 对象。阶段 4 的 .NET 8 骨架调不了真组件，本次纠正。
- .NET Framework 4.8 是 Windows 自带运行时，U8 服务器无需另装运行时，单 exe 拷过去就能跑。
- Java 侧只认 HTTP 契约，网关内部技术栈与平台无关。

## 架构

```
协同平台 (Java/RuoYi, 内网)
   │  HTTP + X-Api-Key/X-U8-Token + X-Idempotency-Key（回写）
   ▼
┌──────────────────────── U8 接口网关 (net48 x86, OWIN 自宿主单 exe) ────────────────────────┐
│ WatchDog 中间件（采集入参/响应/耗时 → JSONL 异步落盘，敏感字段脱敏，慢请求标记）            │
│ 鉴权中间件（X-U8-Token / X-Api-Key 二选一配置，健康检查免密钥）                            │
│ WebApi 控制器（13 端点，入口只做参数校验/账套核对/幂等查重）                               │
│   ├─ 读：SqlU8ReadRepository（只读账号参数化 SQL，不占 STA）                                │
│   └─ 写：ConvertVbDom（映射表 JSON 驱动：请求 → 单据 DOM 中立表示，必填/类型校验）           │
│          → STA 线程池（专用 STA 线程队列）→ CoU8VoucherWriter（ProgID 晚绑定 COM：          │
│            登录 → 灌表头/表体 → 保存取单号 → 可选审核 → ReleaseComObject）                  │
│ 幂等存储（内存 + JSONL 文件，重启恢复）  Swagger /swagger   监控 /watchdog                   │
└────────────────────────────────────────────────────────────────────────────────────────────┘
   │ 只读 SQL（SELECT）              │ COM (VB6, STA)
   ▼                                 ▼
U8 账套库 (SQL Server)          U8 CO/UBAPI 组件 → U8 单据（校验/编码/审核由 U8 做）
```

### STA 原理（一句话版）

VB6 COM 对象是**单线程套间（STA）**：只能在创建它的线程上调用，该线程还要有消息泵。
Web 请求线程是 MTA，直接在请求线程里调用会跨套间封送，轻则极慢、重则挂死串话。
所以网关建固定数量的专用 STA 线程（`U8.StaThreadCount`，默认 4），所有 COM 调用排队投递过去执行，
结果异步回请求线程；单次超时（`U8.StaTimeoutSeconds`，默认 120s）只放弃等待——
COM 调用无法强杀，卡死的调用会占住一个 STA 线程，线程数留余量 + WatchDog 慢请求标记定位。
COM 对象在创建它的 STA 线程上释放（`Marshal.ReleaseComObject` 循环到引用计数归零）。

### ConvertVBDom 映射层

U8 单据组件吃的是它自己的 DOM（表头/表体），不是 JSON。映射表驱动转换：
每单据一份 `mappings/*.json`（来源字段 → U8 字段名/类型/必填/默认值，含登录/保存/审核方法名与单号属性名），
联调时按工厂单据模板**改 JSON 不改代码**。必填缺失/类型错误在进 COM 前就报错（`U8_ERROR`，原因可读）。
当前四份映射（到货/拒收/采购入库/产成品入库）的字段名为占位口径，联调核实前不要开 `CoEnabled`。

## 接口契约

统一信封：`{ success, code, message, data, voucherNo }`；`code` 取值
`OK / MOCK / UNAUTHORIZED / BAD_REQUEST / NOT_IMPLEMENTED / U8_ERROR / INTERNAL`。
除健康检查外所有请求必须带鉴权头（`X-U8-Token` 或 `X-Api-Key`，与 Java `MES_U8_API_KEY` 同值，
模式由 `U8.AuthHeader` 定，默认 Any 任一匹配）。回写另带幂等头 `X-Idempotency-Key`
（body `idempotentKey` 同值兜底，头优先）。

| 方法/路径 | 接口编码 | 说明 |
|---|---|---|
| GET /api/Sys/Health | — | 健康检查（免密钥：状态/模式/账套/CO 开关/STA 队列） |
| POST /api/Sys/Test | 任意 | 一键测试（接口配置页）；真实模式探活只读连接 |
| POST /api/Sys/SqlQuery | PURCHASE_ORDER_QUERY / PRODUCTION_ORDER_QUERY | 源单查询，body 带 interfaceCode；SALES_ORDER_QUERY 二期 501 |
| GET /api/Vendor/Get | MASTER_VENDOR | 供应商（query: accountSet） |
| GET /api/Inventory/Get | MASTER_MATERIAL | 存货档案 |
| GET /api/Warehouse/Get | MASTER_WAREHOUSE | 仓库 |
| GET /api/Department/Get | MASTER_DEPARTMENT | 部门/车间（Java 暂无消费方，预留） |
| GET /api/Inventory/GetCurrentStock | INVENTORY_CURRENT | 现存量（可选 invCode/whCode） |
| POST /api/PurchaseArrivalVoucher/Add | PURCHASE_ARRIVAL_ADD | 采购到货单回写 |
| POST /api/PurchaseRejectVoucher/Add | PURCHASE_REJECT_ADD | 采购拒收单回写 |
| POST /api/PurchaseInVoucher/Add | PURCHASE_IN_ADD | 采购入库单回写 |
| POST /api/ProductInVoucher/Add | PRODUCT_IN_ADD | 产成品入库单回写 |
| POST /api/SaleOutVoucher/Add | SALE_OUT_ADD | 销售出库（二期，501） |
| GET /swagger/ui/index | — | Swagger 文档页（内网运维，调接口仍需鉴权头） |
| GET /watchdog?limit=50&slowOnly=true | — | 最近审计记录 JSON（需鉴权）；完整账在 logs/watchdog/*.jsonl |

回写请求体：`interfaceCode, idempotentKey, accountSet, u8Account, bizNo, vendorCode, whCode,
lines[{invCode, qty, sourceOrderNo, sourceLineNo}]`。
幂等：同键已生成直接返回原单号（内存 + `data/idempotency.jsonl` 文件，重启恢复）；
生产仍建议叠加「按 bizNo 查 U8 单据备注」双保险（网关换机/文件丢失时 U8 单据才是最终账）。

## 配置（App.config 的 appSettings，键 U8.*；环境变量 U8__* 优先）

| 配置 | 说明 | Java 侧对照 |
|---|---|---|
| U8.ListenUrl | 监听地址，默认 `http://+:8088`（端口自选未占用，勿撞 U8 原服务） | MES_U8_BASE_URL=http://U8服务器IP:8088 |
| U8.MockMode | true 模拟 / false 真实（生产必须 false） | MES_U8_MODE=http 才连本网关 |
| U8.ApiKey（环境变量 U8__ApiKey） | 接口密钥，禁止提交真实值 | MES_U8_API_KEY 同值 |
| U8.AuthHeader | Any / X-U8-Token / X-Api-Key | Java 现发 X-Api-Key，Any 即可 |
| U8.AccountSet | 账套标识，请求不一致拒绝（防串账套） | MES_U8_ACCOUNT_SET / 接口配置页账套 |
| U8.OperatorAccount/Password | CO 写单登录 U8 的操作员（制单人）；密码走环境变量 | MES_U8_ACCOUNT |
| U8.ReadOnlyConnectionString | 账套库**只读账号**连接串（只授 SELECT） | —（仅网关持有） |
| U8.CoEnabled | CO 写单总开关，默认 false；联调通过才开 | — |
| U8.CoProgId.* | 各单据 CO 组件 ProgID 占位，联调核实后填 | — |
| U8.ComRegisterPaths | 启动自动 regsvr32 的组件路径（分号分隔，可空） | — |
| U8.StaThreadCount / StaTimeoutSeconds | STA 线程数（默认 4）/ 单次 COM 超时（默认 120s） | — |
| U8.WatchdogDir / SlowRequestMs | 审计 JSONL 目录 / 慢请求阈值（默认 3000ms） | — |
| U8.IdempotencyFile | 幂等记录文件，空=纯内存 | — |
| U8.MappingDir | 单据映射目录（默认 mappings/） | — |
| U8.AutoAudit | 生单后是否自动审核（默认 false 人工审核） | — |

## 构建与部署（U8 Windows 服务器）

前提：.NET Framework 4.8（Win10/Server 2019+ 多数自带）；能访问账套 SQL Server；
U8 客户端/组件环境完整。构建机需要 .NET SDK 或 VS2022（net48 目标包）；
U8 服务器无外网时，NuGet 包提前在构建机 restore 好，产物整目录拷过去。

```powershell
# 构建（有 SDK 的机器；产物为 x86 PE32 单 exe + 依赖 DLL + exe.config + mappings/）
dotnet build src/U8InterfaceService -c Release
# 产物目录 src/U8InterfaceService/bin/Release/net48/ 整目录拷到 U8 服务器，如 D:\U8InterfaceService
```

运行方式三选一：

1. **Windows 服务（推荐）**：
   ```powershell
   sc.exe create U8InterfaceService binPath= "D:\U8InterfaceService\U8InterfaceService.exe --service" start= auto
   sc.exe start U8InterfaceService
   ```
   服务账户需有 U8 组件与账套只读权限；`http://+:` 通配监听在服务账户下通常需 urlacl 授权（见下）。
2. **控制台**（联调期）：直接运行 exe，回车退出；日志同时落 `logs/gateway-*.log`。
3. **IIS 托管**：需另加 `Microsoft.Owin.Host.SystemWeb` 包与 web.config（OWIN Startup 相同），
   应用池**必须启用 32 位应用程序**，身份用有 U8 权限的账号。自宿主已够用时不必上 IIS。

通配监听授权（非管理员运行时执行一次）：
```powershell
netsh http add urlacl url=http://+:8088/ user=Everyone
```

**单文件部署（可选）**：csproj 中取消 Fody/Costura.Fody 两行注释，并添加 `FodyWeavers.xml`：
```xml
<?xml version="1.0" encoding="utf-8"?>
<Weavers><Costura /></Weavers>
```
依赖 DLL 内嵌进 exe，部署只拷 exe + `U8InterfaceService.exe.config` + `mappings/`。
默认关闭：单文件排障看不到依赖版本，首次启动解包临时目录可能被杀毒软件拦截。

安全：Windows 防火墙入站**只放行协同平台服务器 IP** 访问监听端口，绝不对公网开放；
供应商公网流量只到协同平台，永远不直达本网关与 U8。Swagger 页不鉴权，靠防火墙范围兜底。

## 真联调清单（测试账套上逐项完成，禁止直接对生产账套试写）

1. 确认 U8 版本（V13/V16/V18）、启用模块（采购/库存/生产制造/质量/委外）、测试账套可用；
   确认网关机器是 32 位组件可用环境（U8 客户端装好、组件已注册，必要时填 `ComRegisterPaths`）。
2. 建只读账号（只授账套库 SELECT），填连接串；`MockMode=false` 后先验读：
   主数据 5 接口 + 采购/生产订单查询，逐项核对 `SqlU8ReadRepository` 中 SQL 的表名/字段/状态口径
   （已审核过滤、停用过滤、委外订单表、现存量批次汇总），与 U8 界面数据对数。Swagger 页可直接调。
3. 确认 CO/UBAPI 组件与 ProgID、单据模板、编码规则（自动编号还是接口传号）、
   必填字段（部门/业务员/税率/批次等以工厂模板为准）；填 `U8.CoProgId.*` 与 `mappings/*.json`
   （字段名、登录/保存/审核方法名、单号属性名）。
4. 核实 `CoU8VoucherWriter.FillDom` 的灌值形态（属性赋值/集合 Add/DOM 整体传参/数组传参，
   以组件实际形态改这一处）；操作员登录 → 保存取单号 → 按 AutoAudit 策略审核；
   业务错误透传 U8_ERROR，不吞错不重试生单。全部核实后才把 `U8.CoEnabled` 改 true。
5. 验幂等：同 X-Idempotency-Key 重发返回原单号、U8 只生成一张；重启网关后仍命中（文件恢复）；
   再验按 bizNo 查 U8 单据备注的对账路径。
6. 逐单据验收：到货→拒收→采购入库→产成品入库各一张，核对 U8 单据内容、库存变化、审核状态；
   失败路径（数量超源单、仓库停用、必填缺失）Java 回写队列置 FAILED 且原因可读；
   并发压测 STA 队列（多回写同时到，WatchDog 看耗时与慢请求标记）。
7. 审核策略定版：自动/人工与工厂现行流程一致；操作员权限最小化
   （只给所需单据新增/审核，不给删除与财务权限）。
8. 上线前：ApiKey 强随机值（环境变量注入）、防火墙只放行平台 IP、WatchDog/日志磁盘监控与归档、
   备份 App.config 与 mappings（不含密钥的版本进仓库，含密钥的只在服务器）。
