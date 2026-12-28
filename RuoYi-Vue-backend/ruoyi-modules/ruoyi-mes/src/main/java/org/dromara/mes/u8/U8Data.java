package org.dromara.mes.u8;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** U8 适配层数据载体（读同步与回写的统一口径，字段以编码为准不以名称为准）。 */
public final class U8Data {
    private U8Data() {}

    public record Vendor(String vendorCode, String name, String contact, String phone) {}
    public record Material(String invCode, String name, String spec, String unit) {}
    public record Warehouse(String whCode, String name) {}
    public record Stock(String invCode, String whCode, BigDecimal qty) {}

    public record PurchaseOrder(String u8OrderNo, String orderType, String vendorCode, String vendorName,
                                LocalDate orderDate, List<PurchaseOrderLine> lines) {}
    public record PurchaseOrderLine(int lineNo, String invCode, String invName, String spec, String unit,
                                    BigDecimal qty, LocalDate planDate) {}

    public record ProductionOrder(String u8OrderNo, String invCode, String invName, String spec, String unit,
                                  BigDecimal planQty, String whCode, LocalDate planStartDate, LocalDate planFinishDate) {}

    /** 回写请求：idempotentKey 为防重复生单的最后一道闸，接口服务侧须先按此键查 U8 是否已生成。 */
    public record WritebackRequest(String interfaceCode, String idempotentKey, String bizNo,
                                   String vendorCode, String whCode, List<WritebackLine> lines) {}
    public record WritebackLine(String invCode, BigDecimal qty, String sourceOrderNo, Integer sourceLineNo) {}

    public record WritebackResult(boolean success, String voucherNo, String message) {
        public static WritebackResult ok(String voucherNo) { return new WritebackResult(true, voucherNo, "OK"); }
        public static WritebackResult fail(String message) { return new WritebackResult(false, null, message); }
    }
}
