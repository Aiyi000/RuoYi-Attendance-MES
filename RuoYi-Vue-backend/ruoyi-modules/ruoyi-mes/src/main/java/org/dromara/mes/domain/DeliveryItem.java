package org.dromara.mes.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;

/** 送货单行（表 mes_delivery_item）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("mes_delivery_item")
public class DeliveryItem extends MesBaseEntity {

    /** 送货单 id */
    private Long deliveryId;

    /** 采购订单行 id */
    private Long orderItemId;

    /** 来源 U8 订单号 */
    private String u8OrderNo;

    /** 存货编码 */
    private String invCode;

    /** 存货名称快照 */
    private String invName;

    /** 规格快照 */
    private String spec;

    /** 单位 */
    private String unit;

    /** 送货数量 */
    private BigDecimal deliveryQty;

    /** 累计实收 */
    private BigDecimal receivedQty;

    /** 累计合格 */
    private BigDecimal qualifiedQty;

    /** 累计不合格 */
    private BigDecimal unqualifiedQty;

    /** 累计入库 */
    private BigDecimal inboundQty;
}
