package org.dromara.mes.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;


/** 供应商账号绑定（隔离依据）（表 mes_supplier_user）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("mes_supplier_user")
public class SupplierUser extends MesBaseEntity {

    /** 系统账号 sys_user.user_id */
    private Long userId;

    /** 绑定供应商编码 */
    private String vendorCode;
}
