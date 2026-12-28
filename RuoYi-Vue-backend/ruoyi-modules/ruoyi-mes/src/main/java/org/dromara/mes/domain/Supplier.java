package org.dromara.mes.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.time.LocalDateTime;

/** 供应商主数据（U8 同步）（表 mes_supplier）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("mes_supplier")
public class Supplier extends MesBaseEntity {

    /** 供应商编码（U8） */
    private String vendorCode;

    /** 供应商名称 */
    private String name;

    /** 联系人 */
    private String contact;

    /** 联系电话 */
    private String phone;

    /** 是否启用 */
    private Boolean enabled;

    /** 最近同步时间 */
    private LocalDateTime u8SyncedAt;
}
