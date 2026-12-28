package org.dromara.mes.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 工单工序任务（表 mes_work_order_process）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("mes_work_order_process")
public class WorkOrderProcess extends MesBaseEntity {

    /** 工单 id */
    private Long workOrderId;

    /** 工序顺序 */
    private Integer seq;

    /** 工序名称 */
    private String processName;

    /** 是否质检点 */
    private Boolean needInspection;

    /** 是否允许并行 */
    private Boolean allowParallel;

    /** 投入数量 */
    private BigDecimal inputQty;

    /** 合格累计 */
    private BigDecimal qualifiedQty;

    /** 不合格累计 */
    private BigDecimal unqualifiedQty;

    /** NOT_STARTED/RUNNING/DONE */
    private String status;

    /** 开始时间 */
    private LocalDateTime startedAt;

    /** 完成时间 */
    private LocalDateTime finishedAt;

    /** 最近操作人 */
    private String lastOperator;
}
