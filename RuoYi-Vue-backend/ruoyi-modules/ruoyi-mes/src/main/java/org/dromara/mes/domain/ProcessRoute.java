package org.dromara.mes.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;


/** 产品工艺路线（表 mes_process_route）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("mes_process_route")
public class ProcessRoute extends MesBaseEntity {

    /** 产品存货编码 */
    private String invCode;

    /** 产品名称快照 */
    private String invName;

    /** 路线名称 */
    private String name;

    /** 版本号 */
    private Integer versionNo;

    /** 是否启用 */
    private Boolean enabled;
}
