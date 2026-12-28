package org.dromara.mes.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;

/** 入库记录（分批）（表 mes_inbound_record）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("mes_inbound_record")
public class InboundRecord extends MesBaseEntity {

    /** PURCHASE 采购入库 / PRODUCT 产成品入库 */
    private String bizType;

    /** 业务 id（收货行/工单） */
    private Long bizId;

    /** 业务单号快照 */
    private String bizNo;

    /** 存货编码 */
    private String invCode;

    /** 入库数量 */
    private BigDecimal qty;

    /** 仓库编码 */
    private String whCode;

    /** PENDING/DONE/FAILED */
    private String status;

    /** U8 入库单号（回填） */
    private String u8VoucherNo;
}
