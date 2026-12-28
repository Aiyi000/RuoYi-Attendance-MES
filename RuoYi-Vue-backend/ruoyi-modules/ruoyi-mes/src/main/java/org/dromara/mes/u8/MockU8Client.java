package org.dromara.mes.u8;

import org.dromara.mes.config.MesProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;

/**
 * U8 模拟客户端（默认）：返回演示主数据/订单，回写生成模拟单号。
 * 可配置 mes.u8.mock-fail-rate 随机失败，验证回写队列重试链路。不连接真实账套。
 */
@Component
@ConditionalOnProperty(prefix = "mes.u8", name = "mode", havingValue = "mock", matchIfMissing = true)
public class MockU8Client implements U8Client {

    private final MesProperties properties;
    private final AtomicLong seq = new AtomicLong(6000);

    public MockU8Client(MesProperties properties) {
        this.properties = properties;
    }

    @Override public String mode() { return "mock"; }

    @Override
    public U8Data.WritebackResult test(String interfaceCode) {
        return U8Data.WritebackResult.ok("MOCK-OK");
    }

    @Override
    public List<U8Data.Vendor> fetchVendors() {
        return List.of(
            new U8Data.Vendor("V001", "示例铜材供应商", "张经理", "13800000001"),
            new U8Data.Vendor("V002", "示例绝缘材料供应商", "李经理", "13800000002"),
            new U8Data.Vendor("V003", "示例轴承供应商", "王经理", "13800000003"));
    }

    @Override
    public List<U8Data.Material> fetchMaterials() {
        return List.of(
            new U8Data.Material("01070042", "电磁线", "QZ-2/155 1.00", "KG"),
            new U8Data.Material("02040128", "绝缘纸", "DMD 0.25", "KG"),
            new U8Data.Material("03010015", "深沟球轴承", "6205-2RS", "PCS"),
            new U8Data.Material("A100301010", "定子铁芯", "C400-1000", "PCS"),
            new U8Data.Material("A100301006", "转子铁芯", "C400-980", "PCS"));
    }

    @Override
    public List<U8Data.Warehouse> fetchWarehouses() {
        return List.of(
            new U8Data.Warehouse("01", "原材料仓"),
            new U8Data.Warehouse("02", "成品仓"),
            new U8Data.Warehouse("03", "半成品仓"));
    }

    @Override
    public List<U8Data.Stock> fetchStock() {
        return List.of(
            new U8Data.Stock("01070042", "01", new BigDecimal("1250.50")),
            new U8Data.Stock("02040128", "01", new BigDecimal("860.00")),
            new U8Data.Stock("03010015", "01", new BigDecimal("3200")),
            new U8Data.Stock("A100301010", "03", new BigDecimal("46")));
    }

    @Override
    public List<U8Data.PurchaseOrder> fetchPurchaseOrders() {
        LocalDate today = LocalDate.now();
        return List.of(
            new U8Data.PurchaseOrder("CG" + today.toString().replace("-", "").substring(2) + "001", "PURCHASE",
                "V001", "示例铜材供应商", today.minusDays(2),
                List.of(new U8Data.PurchaseOrderLine(1, "01070042", "电磁线", "QZ-2/155 1.00", "KG",
                    new BigDecimal("5000"), today.plusDays(3)))),
            new U8Data.PurchaseOrder("CG" + today.toString().replace("-", "").substring(2) + "002", "PURCHASE",
                "V002", "示例绝缘材料供应商", today.minusDays(1),
                List.of(new U8Data.PurchaseOrderLine(1, "02040128", "绝缘纸", "DMD 0.25", "KG",
                    new BigDecimal("2000"), today.plusDays(5)),
                        new U8Data.PurchaseOrderLine(2, "03010015", "深沟球轴承", "6205-2RS", "PCS",
                    new BigDecimal("1000"), today.plusDays(5)))));
    }

    @Override
    public List<U8Data.ProductionOrder> fetchProductionOrders() {
        LocalDate today = LocalDate.now();
        return List.of(
            new U8Data.ProductionOrder("SC" + today.toString().replace("-", "").substring(2) + "001",
                "A100301010", "定子铁芯", "C400-1000", "PCS", new BigDecimal("100"), "02",
                today, today.plusDays(7)),
            new U8Data.ProductionOrder("SC" + today.toString().replace("-", "").substring(2) + "002",
                "A100301006", "转子铁芯", "C400-980", "PCS", new BigDecimal("80"), "02",
                today.plusDays(1), today.plusDays(8)));
    }

    @Override
    public U8Data.WritebackResult writeback(U8Data.WritebackRequest request) {
        double failRate = properties.getU8().getMockFailRate();
        if (failRate > 0 && ThreadLocalRandom.current().nextDouble() < failRate) {
            return U8Data.WritebackResult.fail("模拟 U8 接口超时（mock-fail-rate）");
        }
        String prefix = switch (request.interfaceCode()) {
            case "PURCHASE_ARRIVAL_ADD" -> "JY";
            case "PURCHASE_REJECT_ADD" -> "JS";
            case "PURCHASE_IN_ADD" -> "CR";
            case "PRODUCT_IN_ADD" -> "PR";
            default -> "U8";
        };
        return U8Data.WritebackResult.ok(prefix + String.format("%010d", seq.incrementAndGet()));
    }
}
