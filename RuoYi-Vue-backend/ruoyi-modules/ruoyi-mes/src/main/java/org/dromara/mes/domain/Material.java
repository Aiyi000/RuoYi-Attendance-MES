package org.dromara.mes.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.time.LocalDateTime;

/** 存货档案（U8 同步）（表 mes_material）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("mes_material")
public class Material extends MesBaseEntity {

    /** 存货编码（U8） */
    private String invCode;

    /** 存货名称 */
    private String name;

    /** 规格型号 */
    private String spec;

    /** 主计量单位 */
    private String unit;

    /** 是否启用 */
    private Boolean enabled;

    /** 最近同步时间 */
    private LocalDateTime u8SyncedAt;
}
