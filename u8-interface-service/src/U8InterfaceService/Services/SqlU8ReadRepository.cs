using System;
using System.Collections.Generic;
using System.Data.SqlClient;
using System.Linq;
using System.Threading;
using System.Threading.Tasks;
using U8InterfaceService.Infrastructure;
using U8InterfaceService.Models;
using U8InterfaceService.Options;

namespace U8InterfaceService.Services
{
    /// <summary>
    /// 真实读仓储：专用只读账号 + 参数化 SQL 查账套库（读走 SQL 是业界共识，写绝不走 SQL）。
    /// 读不涉及 COM，不占 STA 线程。System.Data.SqlClient 为 net48 框架自带。
    /// ⚠️ 下列 SQL 的表名/字段名为 U8 常见口径的占位模板，不同版本（V13/V16/V18）与启用模块字段可能不同，
    /// 联调时必须在测试账套逐项核对（见 README 真联调清单），核对前不要对生产账套启用。
    /// 口径要点：只同步已审核/已下达的订单；停用档案过滤；现存量取 CurrentStock 现存量表（非流水汇总）。
    /// </summary>
    public sealed class SqlU8ReadRepository : IU8ReadRepository
    {
        private readonly U8Options _opt;

        public SqlU8ReadRepository(U8Options opt) { _opt = opt; }

        public async Task<bool> PingAsync(CancellationToken ct)
        {
            using (var conn = new SqlConnection(_opt.ReadOnlyConnectionString))
            {
                await conn.OpenAsync(ct).ConfigureAwait(false);
                using (var cmd = new SqlCommand("SELECT 1", conn))
                {
                    var v = await cmd.ExecuteScalarAsync(ct).ConfigureAwait(false);
                    return v != null && Convert.ToInt32(v) == 1;
                }
            }
        }

        private async Task<List<T>> QueryAsync<T>(string sql, Func<SqlDataReader, T> map,
            CancellationToken ct, params KeyValuePair<string, object>[] parameters)
        {
            SimpleLog.Info("U8只读查询 " + sql.Split('\n')[0].Trim());
            var list = new List<T>();
            using (var conn = new SqlConnection(_opt.ReadOnlyConnectionString))
            {
                await conn.OpenAsync(ct).ConfigureAwait(false);
                using (var cmd = new SqlCommand(sql, conn))
                {
                    foreach (var p in parameters)
                        cmd.Parameters.AddWithValue(p.Key, p.Value ?? DBNull.Value); // 参数化，禁止拼接防注入
                    using (var reader = await cmd.ExecuteReaderAsync(ct).ConfigureAwait(false))
                    {
                        while (await reader.ReadAsync(ct).ConfigureAwait(false))
                            list.Add(map(reader));
                    }
                }
            }
            return list;
        }

        private static KeyValuePair<string, object> P(string name, object value)
        {
            return new KeyValuePair<string, object>(name, value);
        }

        private static string S(SqlDataReader r, string col)
        {
            var v = r[col];
            return v is DBNull ? null : Convert.ToString(v);
        }

        private static decimal D(SqlDataReader r, string col)
        {
            var v = r[col];
            return v is DBNull ? 0m : Convert.ToDecimal(v);
        }

        private static string Date(SqlDataReader r, string col)
        {
            var v = r[col];
            return v is DBNull ? null : Convert.ToDateTime(v).ToString("yyyy-MM-dd");
        }

        // TODO(联调核对): Vendor 表字段 cVenCode/cVenName/cVenPerson/cVenPhone，停用标志 dEndDate
        public Task<List<VendorDto>> GetVendorsAsync(CancellationToken ct)
        {
            return QueryAsync(
                "SELECT cVenCode, cVenName, cVenPerson, cVenPhone FROM Vendor WHERE dEndDate IS NULL",
                r => new VendorDto { VendorCode = S(r, "cVenCode"), Name = S(r, "cVenName"), Contact = S(r, "cVenPerson"), Phone = S(r, "cVenPhone") },
                ct);
        }

        // TODO(联调核对): Inventory 表字段 cInvCode/cInvName/cInvStd/cComUnitCode（计量单位需联 ComputationUnit 取名称）
        public Task<List<MaterialDto>> GetMaterialsAsync(CancellationToken ct)
        {
            return QueryAsync(
                "SELECT cInvCode, cInvName, cInvStd, cComUnitCode FROM Inventory WHERE dSDate IS NULL",
                r => new MaterialDto { InvCode = S(r, "cInvCode"), Name = S(r, "cInvName"), Spec = S(r, "cInvStd"), Unit = S(r, "cComUnitCode") },
                ct);
        }

        // TODO(联调核对): Warehouse 表字段 cWhCode/cWhName
        public Task<List<WarehouseDto>> GetWarehousesAsync(CancellationToken ct)
        {
            return QueryAsync(
                "SELECT cWhCode, cWhName FROM Warehouse",
                r => new WarehouseDto { WhCode = S(r, "cWhCode"), Name = S(r, "cWhName") },
                ct);
        }

        // TODO(联调核对): Department 表字段 cDepCode/cDepName，停用标志 dDepEndDate
        public Task<List<DepartmentDto>> GetDepartmentsAsync(CancellationToken ct)
        {
            return QueryAsync(
                "SELECT cDepCode, cDepName FROM Department WHERE dDepEndDate IS NULL",
                r => new DepartmentDto { DeptCode = S(r, "cDepCode"), Name = S(r, "cDepName") },
                ct);
        }

        // TODO(联调核对): CurrentStock 现存量 iQuantity；批次管理存货同仓多行需按 cInvCode+cWhCode 汇总
        public Task<List<StockDto>> GetCurrentStockAsync(string invCode, string whCode, CancellationToken ct)
        {
            return QueryAsync(
                @"SELECT cInvCode, cWhCode, SUM(iQuantity) AS qty FROM CurrentStock
                  WHERE (@invCode IS NULL OR cInvCode = @invCode) AND (@whCode IS NULL OR cWhCode = @whCode)
                  GROUP BY cInvCode, cWhCode",
                r => new StockDto { InvCode = S(r, "cInvCode"), WhCode = S(r, "cWhCode"), Qty = D(r, "qty") },
                ct, P("@invCode", invCode), P("@whCode", whCode));
        }

        // TODO(联调核对): 采购订单 PO_Pomain/PO_Podetails（委外为 OM_ 前缀表或订单类型区分，须按启用模块核对）；
        // 只取已审核（cVerifier 非空）且未关闭行；增量水位用修改时间字段，联调时确定。
        public async Task<List<PurchaseOrderDto>> GetPurchaseOrdersAsync(SysRequest req, CancellationToken ct)
        {
            var rows = await QueryAsync(
                @"SELECT h.cPOID, h.cVenCode, v.cVenName, h.dPODate, d.ivouchrowno, d.cInvCode,
                         i.cInvName, i.cInvStd, d.cUnitID, d.iQuantity, d.dArriveDate
                  FROM PO_Pomain h
                  JOIN PO_Podetails d ON d.POID = h.POID
                  LEFT JOIN Vendor v ON v.cVenCode = h.cVenCode
                  LEFT JOIN Inventory i ON i.cInvCode = d.cInvCode
                  WHERE h.cVerifier IS NOT NULL
                    AND (@vendorCode IS NULL OR h.cVenCode = @vendorCode)
                    AND (@dateFrom IS NULL OR h.dPODate >= @dateFrom)
                    AND (@dateTo IS NULL OR h.dPODate <= @dateTo)
                  ORDER BY h.cPOID, d.ivouchrowno",
                r => new
                {
                    No = S(r, "cPOID"),
                    Ven = S(r, "cVenCode"),
                    VenName = S(r, "cVenName"),
                    Date = Date(r, "dPODate"),
                    Line = new PurchaseOrderLineDto
                    {
                        LineNo = Convert.ToInt32(r["ivouchrowno"]),
                        InvCode = S(r, "cInvCode"),
                        InvName = S(r, "cInvName"),
                        Spec = S(r, "cInvStd"),
                        Unit = S(r, "cUnitID"),
                        Qty = D(r, "iQuantity"),
                        PlanDate = Date(r, "dArriveDate"),
                    },
                },
                ct, P("@vendorCode", req.VendorCode), P("@dateFrom", req.DateFrom), P("@dateTo", req.DateTo))
                .ConfigureAwait(false);
            return rows.GroupBy(x => x.No).Select(g => new PurchaseOrderDto
            {
                U8OrderNo = g.Key,
                OrderType = "PURCHASE",
                VendorCode = g.First().Ven,
                VendorName = g.First().VenName,
                OrderDate = g.First().Date,
                Lines = g.Select(x => x.Line).ToList(),
            }).ToList();
        }

        // TODO(联调核对): 生产订单 mom_order/mom_orderdetail（生产制造模块）；状态口径（已审核/已下达）与入库仓库字段须核对。
        public Task<List<ProductionOrderDto>> GetProductionOrdersAsync(SysRequest req, CancellationToken ct)
        {
            return QueryAsync(
                @"SELECT h.MoCode, d.InvCode, i.cInvName, i.cInvStd, d.UnitCode, d.Qty, d.WhCode, d.StartDate, d.DueDate
                  FROM mom_order h
                  JOIN mom_orderdetail d ON d.MoId = h.MoId
                  LEFT JOIN Inventory i ON i.cInvCode = d.InvCode
                  WHERE (@dateFrom IS NULL OR d.StartDate >= @dateFrom)
                    AND (@dateTo IS NULL OR d.StartDate <= @dateTo)",
                r => new ProductionOrderDto
                {
                    U8OrderNo = S(r, "MoCode"), InvCode = S(r, "InvCode"), InvName = S(r, "cInvName"),
                    Spec = S(r, "cInvStd"), Unit = S(r, "UnitCode"), PlanQty = D(r, "Qty"),
                    WhCode = S(r, "WhCode"), PlanStartDate = Date(r, "StartDate"), PlanFinishDate = Date(r, "DueDate"),
                },
                ct, P("@dateFrom", req.DateFrom), P("@dateTo", req.DateTo));
        }
    }
}
