package org.dromara.mes.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;


/** 工艺路线工序（表 mes_process_route_step）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("mes_process_route_step")
public class ProcessRouteStep extends MesBaseEntity {

    /** 路线 id */
    private Long routeId;

    /** 工序顺序 */
    private Integer seq;

    /** 工序名称 */
    private String processName;

    /** 是否质检点 */
    private Boolean needInspection;

    /** 是否允许与前序并行报工 */
    private Boolean allowParallel;
}
