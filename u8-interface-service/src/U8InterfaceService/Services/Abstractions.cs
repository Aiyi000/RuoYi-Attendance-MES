using System;
using System.Collections.Generic;
using System.Threading;
using System.Threading.Tasks;
using U8InterfaceService.Models;

namespace U8InterfaceService.Services
{
    /// <summary>未联调异常：CO 写单未启用/销售类二期接口。控制器映射 501 + NOT_IMPLEMENTED，绝不假装成功。</summary>
    public sealed class U8NotImplementedException : Exception
    {
        public U8NotImplementedException(string message) : base(message) { }
    }

    /// <summary>U8 侧业务错误（校验不通过、单据状态不允许等）：映射 502 + U8_ERROR，message 透传给 Java 回写队列。</summary>
    public sealed class U8BusinessException : Exception
    {
        public U8BusinessException(string message) : base(message) { }
    }

    /// <summary>读仓储：源单/主数据/现存量。实现二选一：SqlU8ReadRepository（只读 SQL）/ MockU8ReadRepository（模拟）。读不走 COM，不占 STA 线程。</summary>
    public interface IU8ReadRepository
    {
        Task<List<VendorDto>> GetVendorsAsync(CancellationToken ct);
        Task<List<MaterialDto>> GetMaterialsAsync(CancellationToken ct);
        Task<List<WarehouseDto>> GetWarehousesAsync(CancellationToken ct);
        Task<List<DepartmentDto>> GetDepartmentsAsync(CancellationToken ct);
        Task<List<StockDto>> GetCurrentStockAsync(string invCode, string whCode, CancellationToken ct);
        Task<List<PurchaseOrderDto>> GetPurchaseOrdersAsync(SysRequest req, CancellationToken ct);
        Task<List<ProductionOrderDto>> GetProductionOrdersAsync(SysRequest req, CancellationToken ct);
        /// <summary>连通性自检（接口配置页一键测试）：mock 恒 true；真实模式探活只读连接。</summary>
        Task<bool> PingAsync(CancellationToken ct);
    }

    /// <summary>写单适配：走 U8 CO/UBAPI 业务组件（U8 自身校验/编码/审核），绝不直写 U8 表。真实实现经 STA 线程池调用 COM。</summary>
    public interface IU8VoucherWriter
    {
        /// <summary>生成单据并返回 U8 单号。interfaceCode 区分到货/拒收/采购入库/产成品入库。</summary>
        Task<string> WriteAsync(WritebackRequest req, CancellationToken ct);
    }

    /// <summary>
    /// 幂等存储：同一幂等键已生成过则直接返回原单号（Java 重试/重复提交不重复生单）。
    /// 实现：内存 + JSONL 文件追加（重启恢复）。生产仍建议叠加「按 BizNo 查 U8 单据备注」双保险，
    /// 因为网关文件丢失/换机时本地记录不在，U8 单据本身才是最终账。
    /// </summary>
    public interface IIdempotencyStore
    {
        bool TryGet(string key, out string voucherNo);
        void Save(string key, string voucherNo);
    }
}
