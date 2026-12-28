using Microsoft.Extensions.Options;
using U8InterfaceService.Models;
using U8InterfaceService.Options;

namespace U8InterfaceService.Services;

/// <summary>
/// 真实写单适配骨架：走 U8 CO/UBAPI 业务组件生单（到货/拒收/采购入库/产成品入库），
/// 由 U8 自身做校验、编码、审核流转。绝不直写 U8 表（绕过校验会造成账实不符与对账灾难）。
///
/// ⚠️ 骨架阶段未引用任何 U8 组件、未联调：WriteAsync 明确抛 U8NotImplementedException，
/// 控制器返回 501 NOT_IMPLEMENTED，Java 回写队列会把该单置 FAILED 待核对——绝不假装成功。
///
/// 联调实现步骤（测试账套上逐单据完成，见 README 真联调清单）：
/// 1. 在 U8 应用服务器确认版本与组件：添加 CO 组件 COM/Interop 引用，ProgID 填入 appsettings U8:CoProgIds。
/// 2. 以 OperatorAccount 登录 U8（账套/年度/操作员），构造单据头/行 DOM 或 DTO：
///    头：供应商、仓库、单据日期、来源单号；行：存货、数量、源单行引用（SourceOrderNo/SourceLineNo）。
///    BizNo 与 IdempotentKey 写入单据备注/自定义项，供对账与幂等复查。
/// 3. 调用组件保存（Add），取回 U8 单号；AutoAudit=true 时再调审核接口，否则留人工审核。
/// 4. 组件返回业务错误时抛 U8BusinessException 并透传原文，不要吞错不要重试生单。
/// 5. COM 对象注意释放（Marshal.ReleaseComObject），且组件通常要求 STA 线程/单例串行调用，
///    联调时按组件文档决定是否加全局锁串行化写单（回写队列本身逐条处理，天然低并发）。
/// </summary>
public sealed class CoU8VoucherWriter(IOptions<U8Options> options, ILogger<CoU8VoucherWriter> log) : IU8VoucherWriter
{
    private readonly U8Options _opt = options.Value;

    public Task<string> WriteAsync(WritebackRequest req, CancellationToken ct)
    {
        var progId = req.InterfaceCode switch
        {
            "PURCHASE_ARRIVAL_ADD" => _opt.CoProgIds.GetValueOrDefault("PurchaseArrival"),
            "PURCHASE_REJECT_ADD" => _opt.CoProgIds.GetValueOrDefault("PurchaseReject"),
            "PURCHASE_IN_ADD" => _opt.CoProgIds.GetValueOrDefault("PurchaseIn"),
            "PRODUCT_IN_ADD" => _opt.CoProgIds.GetValueOrDefault("ProductIn"),
            _ => null,
        };
        log.LogWarning("CO写单未联调 interface={Interface} bizNo={BizNo} idempotentKey={Key} progId占位={ProgId}",
            req.InterfaceCode, req.BizNo, req.IdempotentKey, progId);
        throw new U8NotImplementedException(
            $"CO 写单尚未联调（{req.InterfaceCode}）：需在 U8 测试账套完成组件引用与字段映射后实现 CoU8VoucherWriter，当前未生成任何 U8 单据");
    }
}
