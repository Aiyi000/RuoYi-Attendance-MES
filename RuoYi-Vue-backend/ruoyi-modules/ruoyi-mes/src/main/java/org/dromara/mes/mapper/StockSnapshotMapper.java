package org.dromara.mes.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.dromara.mes.domain.StockSnapshot;

/** 现存量快照（U8 同步） Mapper。 */
@Mapper
public interface StockSnapshotMapper extends BaseMapper<StockSnapshot> {
}
