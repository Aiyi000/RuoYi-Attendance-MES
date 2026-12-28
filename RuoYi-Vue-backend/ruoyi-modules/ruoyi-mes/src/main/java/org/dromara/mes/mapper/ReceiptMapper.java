package org.dromara.mes.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.dromara.mes.domain.Receipt;

/** 收货单（扫码收货批次） Mapper。 */
@Mapper
public interface ReceiptMapper extends BaseMapper<Receipt> {
}
