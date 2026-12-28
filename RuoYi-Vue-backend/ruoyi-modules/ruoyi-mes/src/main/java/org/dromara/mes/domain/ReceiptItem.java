package org.dromara.mes.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;

/** 收货行（表 mes_receipt_item）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("mes_receipt_item")
public class ReceiptItem extends MesBaseEntity {

    /** 收货单 id */
    private Long receiptId;

    /** 送货单行 id */
    private Long deliveryItemId;

    /** 存货编码 */
    private String invCode;

    /** 实收数量 */
    private BigDecimal receivedQty;

    /** 合格数量（质检后） */
    private BigDecimal qualifiedQty;

    /** 不合格数量（质检后） */
    private BigDecimal unqualifiedQty;

    /** 已入库数量 */
    private BigDecimal inboundQty;
}
