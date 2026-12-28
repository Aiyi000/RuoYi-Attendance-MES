package org.dromara.mes.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 质检记录（来料/过程）（表 mes_quality_inspection）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("mes_quality_inspection")
public class QualityInspection extends MesBaseEntity {

    /** INCOMING 来料 / PROCESS 过程 */
    private String bizType;

    /** 业务 id（收货单/工单工序） */
    private Long bizId;

    /** 业务单号快照 */
    private String bizNo;

    /** 存货编码 */
    private String invCode;

    /** 合格数量 */
    private BigDecimal qualifiedQty;

    /** 不合格数量 */
    private BigDecimal unqualifiedQty;

    /** PASS/FAIL/PARTIAL */
    private String result;

    /** 检验人 */
    private String inspectorName;

    /** 检验时间 */
    private LocalDateTime inspectedAt;

    /** 现场照片 URL（逗号分隔） */
    private String photoUrls;

    /** 备注 */
    private String remark;
}
