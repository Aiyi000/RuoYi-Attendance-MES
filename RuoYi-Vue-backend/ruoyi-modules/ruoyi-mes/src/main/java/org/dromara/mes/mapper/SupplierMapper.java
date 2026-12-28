package org.dromara.mes.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.dromara.mes.domain.Supplier;

/** 供应商主数据（U8 同步） Mapper。 */
@Mapper
public interface SupplierMapper extends BaseMapper<Supplier> {
}
