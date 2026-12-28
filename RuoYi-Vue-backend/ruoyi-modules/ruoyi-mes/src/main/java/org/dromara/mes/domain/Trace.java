package org.dromara.mes.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;


/** 业务操作追溯（表 mes_trace）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("mes_trace")
public class Trace extends MesBaseEntity {

    /** DELIVERY/RECEIPT/WORK_ORDER/WRITEBACK */
    private String bizType;

    /** 业务 id */
    private Long bizId;

    /** 业务单号 */
    private String bizNo;

    /** 动作 */
    private String action;

    /** 明细 */
    private String detail;

    /** 操作人 */
    private String operatorName;
}
