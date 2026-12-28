package org.dromara.mes.domain;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.mybatis.core.domain.BaseEntity;

import java.io.Serial;

/** MES 实体基类：若依 BaseEntity + 雪花主键 + 逻辑删除 + 乐观锁（照考勤模块口径）。 */
@Data
@EqualsAndHashCode(callSuper = true)
public abstract class MesBaseEntity extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    @TableLogic(value = "0", delval = "1")
    @TableField(fill = FieldFill.INSERT)
    private String delFlag;

    @Version
    @TableField(fill = FieldFill.INSERT)
    private Integer version;
}
