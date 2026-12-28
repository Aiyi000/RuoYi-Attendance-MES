package org.dromara.mes.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;


/** U8 调用日志（表 mes_u8_call_log）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("mes_u8_call_log")
public class U8CallLog extends MesBaseEntity {

    /** 接口编码 */
    private String interfaceCode;

    /** READ/WRITE */
    private String direction;

    /** 请求摘要 */
    private String requestSummary;

    /** 响应摘要 */
    private String responseSummary;

    /** 是否成功 */
    private Boolean success;

    /** 耗时毫秒 */
    private Long costMs;
}
