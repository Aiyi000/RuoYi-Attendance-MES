package org.dromara.mes.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.dromara.mes.domain.InboundRecord;

/** 入库记录（分批） Mapper。 */
@Mapper
public interface InboundRecordMapper extends BaseMapper<InboundRecord> {
}
