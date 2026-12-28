package org.dromara.mes.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.time.LocalDateTime;

/** 仓库（U8 同步）（表 mes_warehouse）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("mes_warehouse")
public class Warehouse extends MesBaseEntity {

    /** 仓库编码（U8） */
    private String whCode;

    /** 仓库名称 */
    private String name;

    /** 是否启用 */
    private Boolean enabled;

    /** 最近同步时间 */
    private LocalDateTime u8SyncedAt;
}
