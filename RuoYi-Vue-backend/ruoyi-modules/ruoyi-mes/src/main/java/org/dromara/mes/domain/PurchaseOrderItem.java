package org.dromara.mes.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;
import java.time.LocalDate;

/** 采购订单行（表 mes_purchase_order_item）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("mes_purchase_order_item")
public class PurchaseOrderItem extends MesBaseEntity {

    /** 订单 id */
    private Long orderId;

    /** 行号 */
    private Integer lineNo;

    /** 存货编码 */
    private String invCode;

    /** 存货名称快照 */
    private String invName;

    /** 规格快照 */
    private String spec;

    /** 单位 */
    private String unit;

    /** 订单数量 */
    private BigDecimal qty;

    /** 累计送货 */
    private BigDecimal deliveredQty;

    /** 累计实收 */
    private BigDecimal receivedQty;

    /** 累计入库 */
    private BigDecimal inboundQty;

    /** 计划到货日期 */
    private LocalDate planDate;
}
