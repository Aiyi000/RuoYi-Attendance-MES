package org.dromara.mes.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 现存量快照（U8 同步）（表 mes_stock_snapshot）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("mes_stock_snapshot")
public class StockSnapshot extends MesBaseEntity {

    /** 存货编码 */
    private String invCode;

    /** 仓库编码 */
    private String whCode;

    /** 现存量 */
    private BigDecimal qty;

    /** 快照时间 */
    private LocalDateTime snapshotAt;
}
