namespace U8InterfaceService.Models;

/// <summary>
/// 统一响应信封，与 Java HttpU8Client 三方对齐（设计文档 §6）：
/// { success, code, message, data, voucherNo }。
/// code：OK 成功 / MOCK 模拟成功（MockMode）/ UNAUTHORIZED 鉴权失败 / BAD_REQUEST 入参错误 /
/// NOT_IMPLEMENTED 未联调（CO 未实现、销售类二期）/ U8_ERROR U8 侧业务错误 / INTERNAL 服务内部错误。
/// 失败一律 success=false，绝不假装成功。
/// </summary>
public sealed record ApiEnvelope(bool Success, string Code, string Message, object? Data = null, string? VoucherNo = null)
{
    public static ApiEnvelope Ok(object? data = null, string? voucherNo = null) => new(true, "OK", "OK", data, voucherNo);
    public static ApiEnvelope Mock(object? data = null, string? voucherNo = null) =>
        new(true, "MOCK", "模拟模式返回，非真实 U8 单据", data, voucherNo);
    public static ApiEnvelope Fail(string code, string message) => new(false, code, message);
}

/// <summary>POST /api/Sys/Test 与 /api/Sys/SqlQuery 的公共入参（Java 侧发送）。</summary>
public sealed class SysRequest
{
    public string InterfaceCode { get; set; } = "";
    public string AccountSet { get; set; } = "";
    public string U8Account { get; set; } = "";
    // SqlQuery 可选过滤（增量同步水位等，联调时按口径启用）
    public string? DateFrom { get; set; }
    public string? DateTo { get; set; }
    public string? VendorCode { get; set; }
}

/// <summary>回写请求（Java WritebackService 组装，字段与 U8Data.WritebackRequest 对齐）。</summary>
public sealed class WritebackRequest
{
    public string InterfaceCode { get; set; } = "";
    /// <summary>幂等键（bizType:bizId）：防重复生单最后一道闸，先查已生成再写。</summary>
    public string IdempotentKey { get; set; } = "";
    public string AccountSet { get; set; } = "";
    public string U8Account { get; set; } = "";
    /// <summary>本系统业务单号（收货单/入库记录等），建议写入 U8 单据备注/自定义项供对账追溯。</summary>
    public string BizNo { get; set; } = "";
    public string VendorCode { get; set; } = "";
    public string WhCode { get; set; } = "";
    public List<WritebackLine> Lines { get; set; } = new();
}

public sealed class WritebackLine
{
    public string InvCode { get; set; } = "";
    public decimal Qty { get; set; }
    /// <summary>来源单号（采购订单号/生产订单号），CO 生单引用源单行。</summary>
    public string? SourceOrderNo { get; set; }
    public int? SourceLineNo { get; set; }
}

// ---- 读同步 DTO（字段名与 Java U8Data 记录一一对应，JSON camelCase）----
public sealed record VendorDto(string VendorCode, string Name, string? Contact, string? Phone);
public sealed record MaterialDto(string InvCode, string Name, string? Spec, string? Unit);
public sealed record WarehouseDto(string WhCode, string Name);
public sealed record DepartmentDto(string DeptCode, string Name);
public sealed record StockDto(string InvCode, string WhCode, decimal Qty);
public sealed record PurchaseOrderDto(string U8OrderNo, string OrderType, string VendorCode, string? VendorName,
    string? OrderDate, List<PurchaseOrderLineDto> Lines);
public sealed record PurchaseOrderLineDto(int LineNo, string InvCode, string? InvName, string? Spec, string? Unit,
    decimal Qty, string? PlanDate);
public sealed record ProductionOrderDto(string U8OrderNo, string InvCode, string? InvName, string? Spec, string? Unit,
    decimal PlanQty, string? WhCode, string? PlanStartDate, string? PlanFinishDate);
