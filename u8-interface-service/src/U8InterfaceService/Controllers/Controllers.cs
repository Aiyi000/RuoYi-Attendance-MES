using Microsoft.AspNetCore.Mvc;
using Microsoft.Extensions.Options;
using U8InterfaceService.Models;
using U8InterfaceService.Options;
using U8InterfaceService.Services;

namespace U8InterfaceService.Controllers;

/// <summary>控制器基类：账套核对、异常到信封/状态码映射、mock 标注。</summary>
public abstract class U8ControllerBase(IOptions<U8Options> options) : ControllerBase
{
    protected U8Options Opt { get; } = options.Value;

    /// <summary>请求账套与服务配置账套不一致时拒绝（防串账套生单）；配置为空时不核对（联调初期）。</summary>
    protected IActionResult? CheckAccountSet(string? requested)
    {
        if (!string.IsNullOrEmpty(Opt.AccountSet) && !string.IsNullOrEmpty(requested)
            && !string.Equals(Opt.AccountSet, requested, StringComparison.OrdinalIgnoreCase))
            return StatusCode(400, ApiEnvelope.Fail("BAD_REQUEST",
                $"账套不一致：请求 {requested}，接口服务配置 {Opt.AccountSet}"));
        return null;
    }

    protected IActionResult Wrap(object data) =>
        Ok(Opt.MockMode ? ApiEnvelope.Mock(data) : ApiEnvelope.Ok(data));

    protected IActionResult Handle(Exception ex) => ex switch
    {
        U8NotImplementedException e => StatusCode(501, ApiEnvelope.Fail("NOT_IMPLEMENTED", e.Message)),
        U8BusinessException e => StatusCode(502, ApiEnvelope.Fail("U8_ERROR", e.Message)),
        _ => StatusCode(500, ApiEnvelope.Fail("INTERNAL", ex.Message)),
    };
}

/// <summary>系统类：健康检查、接口一键测试、源单查询（SQL 封装入口，interfaceCode 区分）。</summary>
[ApiController]
[Route("api/Sys")]
public sealed class SysController(IOptions<U8Options> options, IU8ReadRepository repo, ILogger<SysController> log)
    : U8ControllerBase(options)
{
    [HttpGet("Health")]
    public IActionResult Health() => Ok(ApiEnvelope.Ok(new
    {
        status = "UP",
        mode = Opt.MockMode ? "mock" : "real",
        accountSet = Opt.AccountSet,
        time = DateTime.Now.ToString("yyyy-MM-dd HH:mm:ss"),
    }));

    /// <summary>接口配置页一键测试：Java HttpU8Client.test 调用。mock 恒通；真实模式探活只读连接。</summary>
    [HttpPost("Test")]
    public async Task<IActionResult> Test([FromBody] SysRequest req, CancellationToken ct)
    {
        if (CheckAccountSet(req.AccountSet) is { } bad) return bad;
        try
        {
            var ok = await repo.PingAsync(ct);
            log.LogInformation("接口测试 {Interface} 结果={Ok} mock={Mock}", req.InterfaceCode, ok, Opt.MockMode);
            return ok ? Wrap(new { interfaceCode = req.InterfaceCode, reachable = true })
                      : StatusCode(502, ApiEnvelope.Fail("U8_ERROR", "只读连接探活失败"));
        }
        catch (Exception ex) { return Handle(ex); }
    }

    /// <summary>源单查询：PURCHASE_ORDER_QUERY 采购订单 / PRODUCTION_ORDER_QUERY 生产订单；销售订单二期预留。</summary>
    [HttpPost("SqlQuery")]
    public async Task<IActionResult> SqlQuery([FromBody] SysRequest req, CancellationToken ct)
    {
        if (CheckAccountSet(req.AccountSet) is { } bad) return bad;
        try
        {
            object data = req.InterfaceCode switch
            {
                "PURCHASE_ORDER_QUERY" => await repo.GetPurchaseOrdersAsync(req, ct),
                "PRODUCTION_ORDER_QUERY" => await repo.GetProductionOrdersAsync(req, ct),
                "SALES_ORDER_QUERY" => throw new U8NotImplementedException("销售订单查询为二期预留，尚未实现"),
                _ => throw new U8BusinessException($"未知源单接口编码：{req.InterfaceCode}"),
            };
            return Wrap(data);
        }
        catch (Exception ex) { return Handle(ex); }
    }
}

/// <summary>主数据读：供应商/存货/仓库/部门/现存量（路径与 mes.sql 接口配置种子一致）。</summary>
[ApiController]
[Route("api")]
public sealed class MasterDataController(IOptions<U8Options> options, IU8ReadRepository repo)
    : U8ControllerBase(options)
{
    [HttpGet("Vendor/Get")]
    public async Task<IActionResult> Vendors([FromQuery] string? accountSet, CancellationToken ct)
        => await Guard(accountSet, async () => Wrap(await repo.GetVendorsAsync(ct)));
    [HttpGet("Inventory/Get")]
    public async Task<IActionResult> Materials([FromQuery] string? accountSet, CancellationToken ct)
        => await Guard(accountSet, async () => Wrap(await repo.GetMaterialsAsync(ct)));
    [HttpGet("Warehouse/Get")]
    public async Task<IActionResult> Warehouses([FromQuery] string? accountSet, CancellationToken ct)
        => await Guard(accountSet, async () => Wrap(await repo.GetWarehousesAsync(ct)));
    [HttpGet("Department/Get")]
    public async Task<IActionResult> Departments([FromQuery] string? accountSet, CancellationToken ct)
        => await Guard(accountSet, async () => Wrap(await repo.GetDepartmentsAsync(ct)));
    [HttpGet("Inventory/GetCurrentStock")]
    public async Task<IActionResult> CurrentStock([FromQuery] string? accountSet,
        [FromQuery] string? invCode, [FromQuery] string? whCode, CancellationToken ct)
        => await Guard(accountSet, async () => Wrap(await repo.GetCurrentStockAsync(invCode, whCode, ct)));

    private async Task<IActionResult> Guard(string? accountSet, Func<Task<IActionResult>> body)
    {
        if (CheckAccountSet(accountSet) is { } bad) return bad;
        try { return await body(); } catch (Exception ex) { return Handle(ex); }
    }
}

/// <summary>回写生单：到货/拒收/采购入库/产成品入库（销售出库二期）。幂等键先查后写。</summary>
[ApiController]
[Route("api")]
public sealed class WritebackController(IOptions<U8Options> options, IU8VoucherWriter writer,
    IIdempotencyStore idempotency, ILogger<WritebackController> log) : U8ControllerBase(options)
{
    [HttpPost("PurchaseArrivalVoucher/Add")]
    public Task<IActionResult> Arrival([FromBody] WritebackRequest req, CancellationToken ct) => Write(req, ct);
    [HttpPost("PurchaseRejectVoucher/Add")]
    public Task<IActionResult> Reject([FromBody] WritebackRequest req, CancellationToken ct) => Write(req, ct);
    [HttpPost("PurchaseInVoucher/Add")]
    public Task<IActionResult> PurchaseIn([FromBody] WritebackRequest req, CancellationToken ct) => Write(req, ct);
    [HttpPost("ProductInVoucher/Add")]
    public Task<IActionResult> ProductIn([FromBody] WritebackRequest req, CancellationToken ct) => Write(req, ct);
    [HttpPost("SaleOutVoucher/Add")]
    public IActionResult SaleOut() =>
        StatusCode(501, ApiEnvelope.Fail("NOT_IMPLEMENTED", "销售出库回写为二期预留，尚未实现"));

    private async Task<IActionResult> Write(WritebackRequest req, CancellationToken ct)
    {
        if (CheckAccountSet(req.AccountSet) is { } bad) return bad;
        if (string.IsNullOrWhiteSpace(req.IdempotentKey) || req.Lines.Count == 0)
            return StatusCode(400, ApiEnvelope.Fail("BAD_REQUEST", "idempotentKey 与 lines 必填"));
        // 幂等：同键已生成直接返回原单号（Java 重试/重复提交不重复生单）
        if (idempotency.TryGet(req.IdempotentKey, out var existed))
        {
            log.LogInformation("幂等命中 key={Key} voucherNo={No}", req.IdempotentKey, existed);
            return Ok(Opt.MockMode ? ApiEnvelope.Mock(null, existed) : ApiEnvelope.Ok(null, existed));
        }
        try
        {
            log.LogInformation("回写生单 interface={Interface} bizNo={BizNo} key={Key} lines={Lines} mock={Mock}",
                req.InterfaceCode, req.BizNo, req.IdempotentKey, req.Lines.Count, Opt.MockMode);
            var voucherNo = await writer.WriteAsync(req, ct);
            idempotency.Save(req.IdempotentKey, voucherNo);
            return Ok(Opt.MockMode ? ApiEnvelope.Mock(null, voucherNo) : ApiEnvelope.Ok(null, voucherNo));
        }
        catch (Exception ex)
        {
            log.LogError(ex, "回写失败 interface={Interface} bizNo={BizNo} key={Key}",
                req.InterfaceCode, req.BizNo, req.IdempotentKey);
            return Handle(ex);
        }
    }
}
