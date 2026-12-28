package org.dromara.mes.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** 送货单（表 mes_delivery）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("mes_delivery")
public class Delivery extends MesBaseEntity {

    /** 送货单号 SH */
    private String deliveryNo;

    /** 供应商编码 */
    private String vendorCode;

    /** 供应商名称快照 */
    private String vendorName;

    /** DRAFT/IN_TRANSIT/PART_RECEIVED/RECEIVED/INBOUNDED/REJECTED */
    private String status;

    /** 计划到货日期 */
    private LocalDate planDate;

    /** 二维码校验串 */
    private String qrToken;

    /** 首次打印时间 */
    private LocalDateTime printedAt;

    /** 备注 */
    private String remark;
}
