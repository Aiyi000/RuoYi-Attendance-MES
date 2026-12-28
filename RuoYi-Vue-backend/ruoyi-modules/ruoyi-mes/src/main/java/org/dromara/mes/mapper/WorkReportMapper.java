package org.dromara.mes.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.dromara.mes.domain.WorkReport;

/** 工序报工记录 Mapper。 */
@Mapper
public interface WorkReportMapper extends BaseMapper<WorkReport> {
}
