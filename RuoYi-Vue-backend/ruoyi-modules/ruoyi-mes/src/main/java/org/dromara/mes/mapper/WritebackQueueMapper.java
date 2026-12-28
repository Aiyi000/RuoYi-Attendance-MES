package org.dromara.mes.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.dromara.mes.domain.WritebackQueue;

/** U8 回写队列 Mapper。 */
@Mapper
public interface WritebackQueueMapper extends BaseMapper<WritebackQueue> {
}
