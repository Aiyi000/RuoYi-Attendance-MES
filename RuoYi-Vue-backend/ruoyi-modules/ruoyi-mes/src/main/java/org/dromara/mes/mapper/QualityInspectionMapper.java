package org.dromara.mes.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.dromara.mes.domain.QualityInspection;

/** 质检记录（来料/过程） Mapper。 */
@Mapper
public interface QualityInspectionMapper extends BaseMapper<QualityInspection> {
}
