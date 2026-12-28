package org.dromara.mes.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.time.LocalDateTime;

/** 收货单（扫码收货批次）（表 mes_receipt）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("mes_receipt")
public class Receipt extends MesBaseEntity {

    /** 收货单号 */
    private String receiptNo;

    /** 送货单 id */
    private Long deliveryId;

    /** 送货单号快照 */
    private String deliveryNo;

    /** 供应商编码 */
    private String vendorCode;

    /** RECEIVED/INSPECTED/INBOUNDED */
    private String status;

    /** 收货时间 */
    private LocalDateTime receivedAt;

    /** 收货人 */
    private String operatorName;
}
