package org.dromara.mes.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.dromara.mes.domain.Trace;

/** 业务操作追溯 Mapper。 */
@Mapper
public interface TraceMapper extends BaseMapper<Trace> {
}
