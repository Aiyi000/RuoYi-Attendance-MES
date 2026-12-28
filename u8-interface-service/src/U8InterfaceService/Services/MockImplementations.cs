using U8InterfaceService.Models;

namespace U8InterfaceService.Services;

/// <summary>
/// 模拟读仓储（MockMode=true）：返回与 Java MockU8Client 同口径的演示数据，
/// 用于在没有 U8 的环境里验证 Java http 模式全链路（同步→协同→回写队列→单号回填）。
/// </summary>
public sealed class MockU8ReadRepository : IU8ReadRepository
{
    public Task<bool> PingAsync(CancellationToken ct) => Task.FromResult(true);
    public Task<List<VendorDto>> GetVendorsAsync(CancellationToken ct) => Task.FromResult(new List<VendorDto>
    {
        new("V001", "示例铜材供应商", "张经理", "13800000001"),
        new("V002", "示例绝缘材料供应商", "李经理", "13800000002"),
        new("V003", "示例轴承供应商", "王经理", "13800000003"),
    });
    public Task<List<MaterialDto>> GetMaterialsAsync(CancellationToken ct) => Task.FromResult(new List<MaterialDto>
    {
        new("01070042", "电磁线", "QZ-2/155 1.00", "KG"),
        new("02040128", "绝缘纸", "DMD 0.25", "KG"),
        new("03010015", "深沟球轴承", "6205-2RS", "PCS"),
        new("A100301010", "定子铁芯", "C400-1000", "PCS"),
        new("A100301006", "转子铁芯", "C400-980", "PCS"),
    });
    public Task<List<WarehouseDto>> GetWarehousesAsync(CancellationToken ct) => Task.FromResult(new List<WarehouseDto>
    {
        new("01", "原材料仓"), new("02", "成品仓"), new("03", "半成品仓"),
    });
    public Task<List<DepartmentDto>> GetDepartmentsAsync(CancellationToken ct) => Task.FromResult(new List<DepartmentDto>
    {
        new("01", "生产部"), new("02", "仓库"), new("03", "质检部"),
    });
    public Task<List<StockDto>> GetCurrentStockAsync(string? invCode, string? whCode, CancellationToken ct) =>
        Task.FromResult(new List<StockDto>
        {
            new("01070042", "01", 1250m), new("02040128", "01", 860m), new("A100301010", "02", 320m),
        }.Where(s => (invCode == null || s.InvCode == invCode) && (whCode == null || s.WhCode == whCode)).ToList());
    public Task<List<PurchaseOrderDto>> GetPurchaseOrdersAsync(SysRequest req, CancellationToken ct) =>
        Task.FromResult(new List<PurchaseOrderDto>
        {
            new("CG20261228001", "PURCHASE", "V001", "示例铜材供应商", "2026-12-28",
                new() { new(1, "01070042", "电磁线", "QZ-2/155 1.00", "KG", 5000m, "2027-01-05") }),
        });
    public Task<List<ProductionOrderDto>> GetProductionOrdersAsync(SysRequest req, CancellationToken ct) =>
        Task.FromResult(new List<ProductionOrderDto>
        {
            new("SC20261228001", "A100301010", "定子铁芯", "C400-1000", "PCS", 1000m, "02", "2026-12-29", "2027-01-03"),
        });
}

/// <summary>模拟写单（MockMode=true）：生成 MOCK- 前缀模拟单号，信封 code=MOCK 明示非真实单据。</summary>
public sealed class MockU8VoucherWriter : IU8VoucherWriter
{
    private static long _seq = 6000;
    public Task<string> WriteAsync(WritebackRequest req, CancellationToken ct)
    {
        var prefix = req.InterfaceCode switch
        {
            "PURCHASE_ARRIVAL_ADD" => "JY",
            "PURCHASE_REJECT_ADD" => "JS",
            "PURCHASE_IN_ADD" => "CR",
            "PRODUCT_IN_ADD" => "PR",
            _ => "XX",
        };
        var no = $"MOCK-{prefix}{Interlocked.Increment(ref _seq):D10}";
        return Task.FromResult(no);
    }
}
