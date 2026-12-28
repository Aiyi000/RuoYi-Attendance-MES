package org.dromara.mes.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.dromara.mes.domain.WorkOrder;

/** 生产工单 Mapper。 */
@Mapper
public interface WorkOrderMapper extends BaseMapper<WorkOrder> {
}
