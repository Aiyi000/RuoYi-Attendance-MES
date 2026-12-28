package org.dromara.mes.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;
import java.time.LocalDate;

/** 生产工单（表 mes_work_order）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("mes_work_order")
public class WorkOrder extends MesBaseEntity {

    /** 工单号 WO */
    private String workOrderNo;

    /** 来源 U8 生产订单号 */
    private String u8OrderNo;

    /** 产品存货编码 */
    private String invCode;

    /** 产品名称快照 */
    private String invName;

    /** 规格快照 */
    private String spec;

    /** 单位 */
    private String unit;

    /** 计划数量 */
    private BigDecimal planQty;

    /** 合格累计（末序） */
    private BigDecimal qualifiedQty;

    /** 不合格累计 */
    private BigDecimal unqualifiedQty;

    /** 已入库累计 */
    private BigDecimal inboundQty;

    /** 入库仓库编码 */
    private String whCode;

    /** PENDING/RUNNING/DONE/ABNORMAL */
    private String status;

    /** 是否加急 */
    private Boolean urgent;

    /** 当前工序 */
    private String currentProcess;

    /** 计划开工 */
    private LocalDate planStartDate;

    /** 计划完工 */
    private LocalDate planFinishDate;

    /** 备注 */
    private String remark;
}
