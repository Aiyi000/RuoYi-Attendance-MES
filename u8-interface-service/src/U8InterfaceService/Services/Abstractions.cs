using U8InterfaceService.Models;

namespace U8InterfaceService.Services;

/// <summary>未联调异常：CO 写单未实现/销售类二期接口。控制器映射为 501 + code=NOT_IMPLEMENTED，绝不假装成功。</summary>
public sealed class U8NotImplementedException(string message) : Exception(message);

/// <summary>U8 侧业务错误（校验不通过、单据状态不允许等）：映射 502 + code=U8_ERROR，message 透传给 Java 回写队列。</summary>
public sealed class U8BusinessException(string message) : Exception(message);

/// <summary>读仓储：源单/主数据/现存量。实现二选一：SqlU8ReadRepository（只读 SQL）/ MockU8ReadRepository（模拟）。</summary>
public interface IU8ReadRepository
{
    Task<List<VendorDto>> GetVendorsAsync(CancellationToken ct);
    Task<List<MaterialDto>> GetMaterialsAsync(CancellationToken ct);
    Task<List<WarehouseDto>> GetWarehousesAsync(CancellationToken ct);
    Task<List<DepartmentDto>> GetDepartmentsAsync(CancellationToken ct);
    Task<List<StockDto>> GetCurrentStockAsync(string? invCode, string? whCode, CancellationToken ct);
    Task<List<PurchaseOrderDto>> GetPurchaseOrdersAsync(SysRequest req, CancellationToken ct);
    Task<List<ProductionOrderDto>> GetProductionOrdersAsync(SysRequest req, CancellationToken ct);
    /// <summary>连通性自检（接口配置页一键测试）：mock 恒 true；真实模式探活只读连接。</summary>
    Task<bool> PingAsync(CancellationToken ct);
}

/// <summary>写单适配：走 U8 CO/UBAPI 业务组件（U8 自身校验/编码/审核），绝不直写 U8 表。</summary>
public interface IU8VoucherWriter
{
    /// <summary>生成单据并返回 U8 单号。interfaceCode 区分到货/拒收/采购入库/产成品入库。</summary>
    Task<string> WriteAsync(WritebackRequest req, CancellationToken ct);
}

/// <summary>
/// 幂等存储：同一 idempotentKey 已生成过则直接返回原单号。
/// 骨架为内存实现（重启丢失）；生产联调时须换持久化（本机小表/文件）并叠加「按 BizNo 查 U8 单据备注」双保险。
/// </summary>
public interface IIdempotencyStore
{
    bool TryGet(string key, out string voucherNo);
    void Save(string key, string voucherNo);
}

public sealed class InMemoryIdempotencyStore : IIdempotencyStore
{
    private readonly System.Collections.Concurrent.ConcurrentDictionary<string, string> _map = new();
    public bool TryGet(string key, out string voucherNo) => _map.TryGetValue(key, out voucherNo!);
    public void Save(string key, string voucherNo) => _map[key] = voucherNo;
}
