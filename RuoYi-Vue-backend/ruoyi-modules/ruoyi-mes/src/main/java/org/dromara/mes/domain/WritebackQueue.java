package org.dromara.mes.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.time.LocalDateTime;

/** U8 回写队列（表 mes_writeback_queue）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("mes_writeback_queue")
public class WritebackQueue extends MesBaseEntity {

    /** ARRIVAL/REJECT/PURCHASE_IN/PRODUCT_IN */
    private String bizType;

    /** 业务 id */
    private Long bizId;

    /** 业务单号 */
    private String bizNo;

    /** 幂等键 bizType:bizId */
    private String idempotentKey;

    /** 回写请求 JSON */
    private String payload;

    /** PENDING/PROCESSING/DONE/FAILED */
    private String status;

    /** 重试次数 */
    private Integer retryCount;

    /** 下次重试时间 */
    private LocalDateTime nextRetryAt;

    /** U8 单号（回填） */
    private String u8VoucherNo;

    /** 失败原因 */
    private String errorMsg;
}
