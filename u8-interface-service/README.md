# U8 接口服务（C# / .NET 8）— 骨架说明

部署在 **U8 应用服务器**（Windows）上的独立小服务，是协同平台唯一能碰 U8 的组件：
读走只读 SQL（源单/主数据/现存量），写走 U8 CO/UBAPI 业务组件（到货/拒收/采购入库/产成品入库），
**绝不直写 U8 表**。Java 侧对应 `HttpU8Client`（`mes.u8.mode=http` 时启用），契约三方对齐
（设计文档 §6 / `mes.sql` 接口配置种子 / 本服务）。

> **当前状态：骨架，未联调。** 无 .NET SDK 环境未做编译验证（结构与语法按 .NET 8 编写）；
> CO 写单未引用任何 U8 组件，真实模式下回写明确返回 `501 NOT_IMPLEMENTED`，绝不假装成功。
> `MockMode=true`（默认）时读返回演示数据、写返回 `MOCK-` 前缀模拟单号，信封 `code=MOCK` 明示，
> 用于在没有 U8 的环境验证 Java http 模式全链路。

## 接口契约

统一信封：`{ success, code, message, data, voucherNo }`；`code` 取值
`OK / MOCK / UNAUTHORIZED / BAD_REQUEST / NOT_IMPLEMENTED / U8_ERROR / INTERNAL`。
除健康检查外所有请求必须带头 `X-Api-Key`（与 Java 侧 `MES_U8_API_KEY` 同值）。

| 方法/路径 | 接口编码 | 说明 |
|---|---|---|
| GET /api/Sys/Health | — | 健康检查（免密钥，只返回状态/模式/账套名） |
| POST /api/Sys/Test | 任意 | 一键测试（接口配置页）；真实模式探活只读连接 |
| POST /api/Sys/SqlQuery | PURCHASE_ORDER_QUERY / PRODUCTION_ORDER_QUERY | 源单查询，body 带 interfaceCode 区分；SALES_ORDER_QUERY 二期返回 501 |
| GET /api/Vendor/Get | MASTER_VENDOR | 供应商（query: accountSet, u8Account） |
| GET /api/Inventory/Get | MASTER_MATERIAL | 存货档案 |
| GET /api/Warehouse/Get | MASTER_WAREHOUSE | 仓库 |
| GET /api/Department/Get | MASTER_DEPARTMENT | 部门/车间（Java 暂无消费方，预留） |
| GET /api/Inventory/GetCurrentStock | INVENTORY_CURRENT | 现存量（可选 invCode/whCode 过滤） |
| POST /api/PurchaseArrivalVoucher/Add | PURCHASE_ARRIVAL_ADD | 采购到货单回写 |
| POST /api/PurchaseRejectVoucher/Add | PURCHASE_REJECT_ADD | 采购拒收单回写 |
| POST /api/PurchaseInVoucher/Add | PURCHASE_IN_ADD | 采购入库单回写 |
| POST /api/ProductInVoucher/Add | PRODUCT_IN_ADD | 产成品入库单回写 |
| POST /api/SaleOutVoucher/Add | SALE_OUT_ADD | 销售出库（二期，501） |

回写请求体：`interfaceCode, idempotentKey, accountSet, u8Account, bizNo, vendorCode, whCode,
lines[{invCode, qty, sourceOrderNo, sourceLineNo}]`。幂等：同 `idempotentKey` 已生成直接返回原单号
（骨架为内存存储，重启丢失；生产须换持久化并叠加按 bizNo 查 U8 单据备注双保险）。

## 配置（appsettings.json 的 U8 节 / 环境变量 U8__*）

| 配置 | 说明 | Java 侧对照 |
|---|---|---|
| U8:MockMode | true 模拟 / false 真实（生产必须 false） | MES_U8_MODE=http 才连本服务 |
| U8:ApiKey（环境变量 U8__ApiKey） | 接口密钥，禁止提交真实值 | MES_U8_API_KEY 同值 |
| U8:AccountSet | 账套标识，请求不一致时拒绝（防串账套） | MES_U8_ACCOUNT_SET / 接口配置页账套 |
| U8:OperatorAccount/Password | CO 写单登录 U8 的操作员（制单人） | MES_U8_ACCOUNT |
| U8:ReadOnlyConnectionString | 账套库**只读账号**连接串（只授 SELECT） | —（仅本服务持有） |
| U8:CoProgIds:* | 各单据 CO 组件 ProgID 占位，联调核实后填 | — |
| U8:AutoAudit | 生单后是否自动审核（默认 false 人工审核） | — |
| Urls | 监听地址，默认 http://0.0.0.0:8088 | MES_U8_BASE_URL=http://U8服务器IP:8088 |

## 部署到 U8 Windows 服务器

前提：.NET 8 运行时（或 SDK 构建后自包含发布）；服务器能访问账套 SQL Server；
U8 客户端/组件环境完整（CO 组件依赖 U8 安装）。构建机无外网时，
`Microsoft.Data.SqlClient` 等 NuGet 包需提前带入离线源。

```powershell
# 构建（有 SDK 的机器）
dotnet publish src/U8InterfaceService -c Release -o publish
# 拷 publish 到 U8 服务器，如 D:\U8InterfaceService
```

运行方式二选一：

1. **Windows 服务（推荐）**：csproj 取消 `Microsoft.Extensions.Hosting.WindowsServices` 包注释、
   Program.cs 取消 `UseWindowsService()` 注释后重新发布；
   `sc.exe create U8InterfaceService binPath= "D:\U8InterfaceService\U8InterfaceService.exe" start= auto`，
   服务账户需有 U8 组件与账套只读访问权限。
2. **IIS 托管**：安装 ASP.NET Core Hosting Bundle，建站点指向 publish 目录，
   应用池选「无托管代码」，身份用有 U8 权限的域/本地账号。

安全：Windows 防火墙入站规则**只放行协同平台服务器 IP** 访问 8088 端口，
绝不对公网开放；供应商公网流量只到协同平台，永远不直达本服务与 U8。

## 真联调清单（测试账套上逐项完成，禁止直接对生产账套试写）

1. 确认 U8 版本（V13/V16/V18）、启用模块（采购/库存/生产制造/质量/委外）、测试账套可用。
2. 建只读账号（只授账套库 SELECT），填连接串；`MockMode=false` 后先验读：
   主数据 5 接口 + 采购/生产订单查询，逐项核对 `SqlU8ReadRepository` 中 SQL 的表名/字段/状态口径
   （已审核过滤、停用过滤、委外订单表、现存量批次汇总），与 U8 界面数据对数。
3. 确认 CO/UBAPI 组件与 ProgID、单据模板、编码规则（自动编号还是接口传号）、
   必填字段（部门/业务员/税率/批次等以工厂单据模板为准），填 `CoProgIds`。
4. 实现 `CoU8VoucherWriter`（文件头注释有步骤）：操作员登录 → 头/行构造（bizNo+幂等键写备注/自定义项）
   → 保存取单号 → 按 AutoAudit 策略审核；业务错误透传 U8_ERROR，不吞错不重试生单。
5. 幂等换持久化存储；验证同 idempotentKey 重发返回原单号、U8 只生成一张。
6. 逐单据验收：到货→拒收→采购入库→产成品入库各一张，核对 U8 单据内容、库存变化、审核状态；
   再验失败路径（数量超源单、仓库停用等）Java 回写队列置 FAILED 且原因可读。
7. 审核策略定版：自动审核还是人工审核与工厂现行流程一致；操作员权限最小化
   （只给所需单据新增/审核权限，不给删除与财务权限）。
8. 上线前：改 ApiKey 为强随机值、防火墙只放行平台 IP、日志留存与磁盘监控、
   备份 appsettings（不含密钥的版本进仓库，含密钥的只在服务器）。
