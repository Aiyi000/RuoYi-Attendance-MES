package org.dromara.mes.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.time.LocalDate;

/** 采购/委外订单（U8 同步）（表 mes_purchase_order）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("mes_purchase_order")
public class PurchaseOrder extends MesBaseEntity {

    /** U8 订单号 */
    private String u8OrderNo;

    /** PURCHASE 采购 / OUTSOURCE 委外 */
    private String orderType;

    /** 供应商编码 */
    private String vendorCode;

    /** 供应商名称快照 */
    private String vendorName;

    /** 订单日期 */
    private LocalDate orderDate;

    /** SYNCED/CLOSED */
    private String status;

    /** PENDING/ACCEPTED/REJECTED 接单状态 */
    private String acceptStatus;

    /** 备注 */
    private String remark;
}
