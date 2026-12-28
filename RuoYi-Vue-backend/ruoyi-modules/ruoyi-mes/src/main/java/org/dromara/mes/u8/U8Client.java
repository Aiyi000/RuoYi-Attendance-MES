package org.dromara.mes.u8;

import java.util.List;

/**
 * U8 适配层接口：唯一碰 U8 的边界。
 * 读走只读 SQL 封装（源单/主数据/现存量），写走 CO 业务组件（到货/拒收/入库/产成品入库），
 * 绝不直写 U8 表。实现：MockU8Client（默认模拟）/ HttpU8Client（C# 接口服务骨架，默认关）。
 */
public interface U8Client {

    /** 模式标识 mock/http */
    String mode();

    /** 接口连通性测试（接口配置页一键测试） */
    U8Data.WritebackResult test(String interfaceCode);

    List<U8Data.Vendor> fetchVendors();
    List<U8Data.Material> fetchMaterials();
    List<U8Data.Warehouse> fetchWarehouses();
    List<U8Data.Stock> fetchStock();
    List<U8Data.PurchaseOrder> fetchPurchaseOrders();
    List<U8Data.ProductionOrder> fetchProductionOrders();

    /** 回写单据（到货/拒收/采购入库/产成品入库），interfaceCode 区分单据类型。 */
    U8Data.WritebackResult writeback(U8Data.WritebackRequest request);
}
