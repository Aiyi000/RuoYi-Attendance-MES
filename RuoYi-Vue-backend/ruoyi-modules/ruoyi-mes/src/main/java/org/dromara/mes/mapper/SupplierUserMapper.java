package org.dromara.mes.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.dromara.mes.domain.SupplierUser;

/** 供应商账号绑定（隔离依据） Mapper。 */
@Mapper
public interface SupplierUserMapper extends BaseMapper<SupplierUser> {
}
