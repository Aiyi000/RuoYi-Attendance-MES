package org.dromara.mes.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 工序报工记录（表 mes_work_report）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("mes_work_report")
public class WorkReport extends MesBaseEntity {

    /** 工单 id */
    private Long workOrderId;

    /** 工序任务 id */
    private Long processId;

    /** 工序名称快照 */
    private String processName;

    /** 本次合格 */
    private BigDecimal qualifiedQty;

    /** 本次不合格 */
    private BigDecimal unqualifiedQty;

    /** 报工人 */
    private String reporterName;

    /** 报工时间 */
    private LocalDateTime reportedAt;

    /** 备注 */
    private String remark;
}
