using System;
using System.Collections.Generic;
using System.Linq;
using System.Threading;
using System.Threading.Tasks;
using U8InterfaceService.Models;

namespace U8InterfaceService.Services
{
    /// <summary>
    /// 模拟读仓储（MockMode=true）：返回与 Java MockU8Client 同口径的演示数据，
    /// 用于在没有 U8 的环境里验证 Java http 模式全链路（同步→协同→回写队列→单号回填）。
    /// </summary>
    public sealed class MockU8ReadRepository : IU8ReadRepository
    {
        public Task<bool> PingAsync(CancellationToken ct) { return Task.FromResult(true); }

        public Task<List<VendorDto>> GetVendorsAsync(CancellationToken ct)
        {
            return Task.FromResult(new List<VendorDto>
            {
                new VendorDto { VendorCode = "V001", Name = "示例铜材供应商", Contact = "张经理", Phone = "13800000001" },
                new VendorDto { VendorCode = "V002", Name = "示例绝缘材料供应商", Contact = "李经理", Phone = "13800000002" },
                new VendorDto { VendorCode = "V003", Name = "示例轴承供应商", Contact = "王经理", Phone = "13800000003" },
            });
        }

        public Task<List<MaterialDto>> GetMaterialsAsync(CancellationToken ct)
        {
            return Task.FromResult(new List<MaterialDto>
            {
                new MaterialDto { InvCode = "01070042", Name = "电磁线", Spec = "QZ-2/155 1.00", Unit = "KG" },
                new MaterialDto { InvCode = "02040128", Name = "绝缘纸", Spec = "DMD 0.25", Unit = "KG" },
                new MaterialDto { InvCode = "03010015", Name = "深沟球轴承", Spec = "6205-2RS", Unit = "PCS" },
                new MaterialDto { InvCode = "A100301010", Name = "定子铁芯", Spec = "C400-1000", Unit = "PCS" },
                new MaterialDto { InvCode = "A100301006", Name = "转子铁芯", Spec = "C400-980", Unit = "PCS" },
            });
        }

        public Task<List<WarehouseDto>> GetWarehousesAsync(CancellationToken ct)
        {
            return Task.FromResult(new List<WarehouseDto>
            {
                new WarehouseDto { WhCode = "01", Name = "原材料仓" },
                new WarehouseDto { WhCode = "02", Name = "成品仓" },
                new WarehouseDto { WhCode = "03", Name = "半成品仓" },
            });
        }

        public Task<List<DepartmentDto>> GetDepartmentsAsync(CancellationToken ct)
        {
            return Task.FromResult(new List<DepartmentDto>
            {
                new DepartmentDto { DeptCode = "01", Name = "生产部" },
                new DepartmentDto { DeptCode = "02", Name = "仓库" },
                new DepartmentDto { DeptCode = "03", Name = "质检部" },
            });
        }

        public Task<List<StockDto>> GetCurrentStockAsync(string invCode, string whCode, CancellationToken ct)
        {
            var all = new List<StockDto>
            {
                new StockDto { InvCode = "01070042", WhCode = "01", Qty = 1250m },
                new StockDto { InvCode = "02040128", WhCode = "01", Qty = 860m },
                new StockDto { InvCode = "A100301010", WhCode = "02", Qty = 320m },
            };
            return Task.FromResult(all
                .Where(s => (invCode == null || s.InvCode == invCode) && (whCode == null || s.WhCode == whCode))
                .ToList());
        }

        public Task<List<PurchaseOrderDto>> GetPurchaseOrdersAsync(SysRequest req, CancellationToken ct)
        {
            return Task.FromResult(new List<PurchaseOrderDto>
            {
                new PurchaseOrderDto
                {
                    U8OrderNo = "CG20261228001", OrderType = "PURCHASE", VendorCode = "V001",
                    VendorName = "示例铜材供应商", OrderDate = "2026-12-28",
                    Lines = new List<PurchaseOrderLineDto>
                    {
                        new PurchaseOrderLineDto
                        {
                            LineNo = 1, InvCode = "01070042", InvName = "电磁线",
                            Spec = "QZ-2/155 1.00", Unit = "KG", Qty = 5000m, PlanDate = "2027-01-05",
                        },
                    },
                },
            });
        }

        public Task<List<ProductionOrderDto>> GetProductionOrdersAsync(SysRequest req, CancellationToken ct)
        {
            return Task.FromResult(new List<ProductionOrderDto>
            {
                new ProductionOrderDto
                {
                    U8OrderNo = "SC20261228001", InvCode = "A100301010", InvName = "定子铁芯",
                    Spec = "C400-1000", Unit = "PCS", PlanQty = 1000m, WhCode = "02",
                    PlanStartDate = "2026-12-29", PlanFinishDate = "2027-01-03",
                },
            });
        }
    }

    /// <summary>模拟写单（MockMode=true）：生成 MOCK- 前缀模拟单号，信封 code=MOCK 明示非真实单据。不经 STA/COM。</summary>
    public sealed class MockU8VoucherWriter : IU8VoucherWriter
    {
        private static long _seq = 6000;

        public Task<string> WriteAsync(WritebackRequest req, CancellationToken ct)
        {
            string prefix;
            switch (req.InterfaceCode)
            {
                case "PURCHASE_ARRIVAL_ADD": prefix = "JY"; break;
                case "PURCHASE_REJECT_ADD": prefix = "JS"; break;
                case "PURCHASE_IN_ADD": prefix = "CR"; break;
                case "PRODUCT_IN_ADD": prefix = "PR"; break;
                default: prefix = "XX"; break;
            }
            var no = string.Format("MOCK-{0}{1:D10}", prefix, Interlocked.Increment(ref _seq));
            return Task.FromResult(no);
        }
    }
}
