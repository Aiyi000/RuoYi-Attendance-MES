using Microsoft.Data.SqlClient;
using Microsoft.Extensions.Options;
using U8InterfaceService.Models;
using U8InterfaceService.Options;

namespace U8InterfaceService.Services;

/// <summary>
/// 真实读仓储骨架：专用只读账号 + 参数化 SQL 查账套库（读走 SQL 是业界共识，写绝不走 SQL）。
/// ⚠️ 下列 SQL 的表名/字段名为 U8 常见口径的占位模板，不同版本（V13/V16/V18）与启用模块字段可能不同，
/// 联调时必须在测试账套逐项核对（见 README 真联调清单），核对前不要对生产账套启用。
/// 口径要点：只同步已审核/已下达的订单；停用档案过滤；现存量取 CurrentStock 现存量表（非流水汇总）。
/// </summary>
public sealed class SqlU8ReadRepository(IOptions<U8Options> options, ILogger<SqlU8ReadRepository> log) : IU8ReadRepository
{
    private readonly U8Options _opt = options.Value;

    private SqlConnection Open() => new(_opt.ReadOnlyConnectionString);

    public async Task<bool> PingAsync(CancellationToken ct)
    {
        await using var conn = Open();
        await conn.OpenAsync(ct);
        await using var cmd = new SqlCommand("SELECT 1", conn);
        return (int)(await cmd.ExecuteScalarAsync(ct) ?? 0) == 1;
    }

    private async Task<List<T>> QueryAsync<T>(string sql, Func<SqlDataReader, T> map,
        CancellationToken ct, params (string, object?)[] parameters)
    {
        log.LogInformation("U8只读查询 {Sql}", sql.Split('\n')[0]);
        await using var conn = Open();
        await conn.OpenAsync(ct);
        await using var cmd = new SqlCommand(sql, conn);
        foreach (var (name, value) in parameters)
            cmd.Parameters.AddWithValue(name, value ?? DBNull.Value); // 参数化，禁止字符串拼接防注入
        var list = new List<T>();
        await using var reader = await cmd.ExecuteReaderAsync(ct);
        while (await reader.ReadAsync(ct)) list.Add(map(reader));
        return list;
    }

    private static string? S(SqlDataReader r, string col) => r[col] is DBNull ? null : Convert.ToString(r[col]);
    private static decimal D(SqlDataReader r, string col) => r[col] is DBNull ? 0m : Convert.ToDecimal(r[col]);
    private static string? Date(SqlDataReader r, string col) =>
        r[col] is DBNull ? null : Convert.ToDateTime(r[col]).ToString("yyyy-MM-dd");

    // TODO(联调核对): Vendor 表字段 cVenCode/cVenName/cVenPerson/cVenPhone，停用标志 dEndDate
    public Task<List<VendorDto>> GetVendorsAsync(CancellationToken ct) => QueryAsync(
        "SELECT cVenCode, cVenName, cVenPerson, cVenPhone FROM Vendor WHERE dEndDate IS NULL",
        r => new VendorDto(S(r, "cVenCode")!, S(r, "cVenName")!, S(r, "cVenPerson"), S(r, "cVenPhone")), ct);

    // TODO(联调核对): Inventory 表字段 cInvCode/cInvName/cInvStd/cComUnitCode（计量单位需联 ComputationUnit 取名称）
    public Task<List<MaterialDto>> GetMaterialsAsync(CancellationToken ct) => QueryAsync(
        "SELECT cInvCode, cInvName, cInvStd, cComUnitCode FROM Inventory WHERE dSDate IS NULL",
        r => new MaterialDto(S(r, "cInvCode")!, S(r, "cInvName")!, S(r, "cInvStd"), S(r, "cComUnitCode")), ct);

    // TODO(联调核对): Warehouse 表字段 cWhCode/cWhName
    public Task<List<WarehouseDto>> GetWarehousesAsync(CancellationToken ct) => QueryAsync(
        "SELECT cWhCode, cWhName FROM Warehouse",
        r => new WarehouseDto(S(r, "cWhCode")!, S(r, "cWhName")!), ct);

    // TODO(联调核对): Department 表字段 cDepCode/cDepName，停用标志 dDepEndDate
    public Task<List<DepartmentDto>> GetDepartmentsAsync(CancellationToken ct) => QueryAsync(
        "SELECT cDepCode, cDepName FROM Department WHERE dDepEndDate IS NULL",
        r => new DepartmentDto(S(r, "cDepCode")!, S(r, "cDepName")!), ct);

    // TODO(联调核对): CurrentStock 现存量 iQuantity；批次管理存货同仓多行需按 cInvCode+cWhCode 汇总
    public Task<List<StockDto>> GetCurrentStockAsync(string? invCode, string? whCode, CancellationToken ct) => QueryAsync(
        @"SELECT cInvCode, cWhCode, SUM(iQuantity) AS qty FROM CurrentStock
          WHERE (@invCode IS NULL OR cInvCode = @invCode) AND (@whCode IS NULL OR cWhCode = @whCode)
          GROUP BY cInvCode, cWhCode",
        r => new StockDto(S(r, "cInvCode")!, S(r, "cWhCode")!, D(r, "qty")), ct,
        ("@invCode", invCode), ("@whCode", whCode));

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
            r => (No: S(r, "cPOID")!, Ven: S(r, "cVenCode")!, VenName: S(r, "cVenName"), Date: Date(r, "dPODate"),
                  Line: new PurchaseOrderLineDto(Convert.ToInt32(r["ivouchrowno"]), S(r, "cInvCode")!,
                      S(r, "cInvName"), S(r, "cInvStd"), S(r, "cUnitID"), D(r, "iQuantity"), Date(r, "dArriveDate"))),
            ct, ("@vendorCode", req.VendorCode), ("@dateFrom", req.DateFrom), ("@dateTo", req.DateTo));
        return rows.GroupBy(x => x.No).Select(g => new PurchaseOrderDto(
            g.Key, "PURCHASE", g.First().Ven, g.First().VenName, g.First().Date,
            g.Select(x => x.Line).ToList())).ToList();
    }

    // TODO(联调核对): 生产订单 mom_order/mom_orderdetail（生产制造模块）；状态口径（已审核/已下达）与入库仓库字段须核对。
    public Task<List<ProductionOrderDto>> GetProductionOrdersAsync(SysRequest req, CancellationToken ct) => QueryAsync(
        @"SELECT h.MoCode, d.InvCode, i.cInvName, i.cInvStd, d.UnitCode, d.Qty, d.WhCode, d.StartDate, d.DueDate
          FROM mom_order h
          JOIN mom_orderdetail d ON d.MoId = h.MoId
          LEFT JOIN Inventory i ON i.cInvCode = d.InvCode
          WHERE (@dateFrom IS NULL OR d.StartDate >= @dateFrom)
            AND (@dateTo IS NULL OR d.StartDate <= @dateTo)",
        r => new ProductionOrderDto(S(r, "MoCode")!, S(r, "InvCode")!, S(r, "cInvName"), S(r, "cInvStd"),
            S(r, "UnitCode"), D(r, "Qty"), S(r, "WhCode"), Date(r, "StartDate"), Date(r, "DueDate")),
        ct, ("@dateFrom", req.DateFrom), ("@dateTo", req.DateTo));
}
