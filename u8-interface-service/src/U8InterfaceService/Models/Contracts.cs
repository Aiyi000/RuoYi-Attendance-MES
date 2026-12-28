using System.Collections.Generic;

namespace U8InterfaceService.Models
{
    /// <summary>
    /// 统一响应信封，与 Java HttpU8Client 三方对齐（设计文档 §6），本次网关升级不改契约：
    /// { success, code, message, data, voucherNo }，JSON camelCase（Newtonsoft 契约解析器）。
    /// code：OK / MOCK（模拟）/ UNAUTHORIZED / BAD_REQUEST / NOT_IMPLEMENTED（未联调）/
    /// U8_ERROR（U8 业务错误）/ INTERNAL。失败一律 success=false，绝不假装成功。
    /// </summary>
    public sealed class ApiEnvelope
    {
        public bool Success { get; set; }
        public string Code { get; set; }
        public string Message { get; set; }
        public object Data { get; set; }
        public string VoucherNo { get; set; }

        public static ApiEnvelope Ok(object data = null, string voucherNo = null)
        {
            return new ApiEnvelope { Success = true, Code = "OK", Message = "OK", Data = data, VoucherNo = voucherNo };
        }

        public static ApiEnvelope Mock(object data = null, string voucherNo = null)
        {
            return new ApiEnvelope { Success = true, Code = "MOCK", Message = "模拟模式返回，非真实 U8 单据", Data = data, VoucherNo = voucherNo };
        }

        public static ApiEnvelope Fail(string code, string message)
        {
            return new ApiEnvelope { Success = false, Code = code, Message = message };
        }
    }

    /// <summary>POST /api/Sys/Test 与 /api/Sys/SqlQuery 的公共入参（Java 侧发送）。</summary>
    public sealed class SysRequest
    {
        public string InterfaceCode { get; set; }
        public string AccountSet { get; set; }
        public string U8Account { get; set; }
        // SqlQuery 可选过滤（增量同步水位等，联调时按口径启用）
        public string DateFrom { get; set; }
        public string DateTo { get; set; }
        public string VendorCode { get; set; }
    }

    /// <summary>
    /// 回写请求（Java WritebackService 组装，字段与 U8Data.WritebackRequest 对齐）。
    /// 幂等键双通道：请求头 X-Idempotency-Key 优先，body idempotentKey 兜底（兼容旧 Java）。
    /// </summary>
    public sealed class WritebackRequest
    {
        public string InterfaceCode { get; set; }
        /// <summary>幂等键（bizType:bizId）：防重复生单最后一道闸，先查已生成再写。</summary>
        public string IdempotentKey { get; set; }
        public string AccountSet { get; set; }
        public string U8Account { get; set; }
        /// <summary>本系统业务单号，建议写入 U8 单据备注/自定义项供对账追溯（映射表 cMemo）。</summary>
        public string BizNo { get; set; }
        public string VendorCode { get; set; }
        public string WhCode { get; set; }
        public List<WritebackLine> Lines { get; set; }

        public WritebackRequest() { Lines = new List<WritebackLine>(); }
    }

    public sealed class WritebackLine
    {
        public string InvCode { get; set; }
        public decimal Qty { get; set; }
        /// <summary>来源单号（采购订单号/生产订单号），CO 生单引用源单行。</summary>
        public string SourceOrderNo { get; set; }
        public int? SourceLineNo { get; set; }
    }

    // ---- 读同步 DTO（字段名与 Java U8Data 一一对应，JSON camelCase）----
    public sealed class VendorDto
    {
        public string VendorCode { get; set; }
        public string Name { get; set; }
        public string Contact { get; set; }
        public string Phone { get; set; }
    }

    public sealed class MaterialDto
    {
        public string InvCode { get; set; }
        public string Name { get; set; }
        public string Spec { get; set; }
        public string Unit { get; set; }
    }

    public sealed class WarehouseDto
    {
        public string WhCode { get; set; }
        public string Name { get; set; }
    }

    public sealed class DepartmentDto
    {
        public string DeptCode { get; set; }
        public string Name { get; set; }
    }

    public sealed class StockDto
    {
        public string InvCode { get; set; }
        public string WhCode { get; set; }
        public decimal Qty { get; set; }
    }

    public sealed class PurchaseOrderDto
    {
        public string U8OrderNo { get; set; }
        public string OrderType { get; set; }
        public string VendorCode { get; set; }
        public string VendorName { get; set; }
        public string OrderDate { get; set; }
        public List<PurchaseOrderLineDto> Lines { get; set; }

        public PurchaseOrderDto() { Lines = new List<PurchaseOrderLineDto>(); }
    }

    public sealed class PurchaseOrderLineDto
    {
        public int LineNo { get; set; }
        public string InvCode { get; set; }
        public string InvName { get; set; }
        public string Spec { get; set; }
        public string Unit { get; set; }
        public decimal Qty { get; set; }
        public string PlanDate { get; set; }
    }

    public sealed class ProductionOrderDto
    {
        public string U8OrderNo { get; set; }
        public string InvCode { get; set; }
        public string InvName { get; set; }
        public string Spec { get; set; }
        public string Unit { get; set; }
        public decimal PlanQty { get; set; }
        public string WhCode { get; set; }
        public string PlanStartDate { get; set; }
        public string PlanFinishDate { get; set; }
    }
}
