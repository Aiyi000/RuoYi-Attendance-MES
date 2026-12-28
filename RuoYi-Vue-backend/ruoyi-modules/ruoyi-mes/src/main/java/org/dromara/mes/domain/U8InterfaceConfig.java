package org.dromara.mes.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.time.LocalDateTime;

/** U8 接口配置（表 mes_u8_interface_config）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("mes_u8_interface_config")
public class U8InterfaceConfig extends MesBaseEntity {

    /** 接口编码 */
    private String interfaceCode;

    /** 接口名称 */
    private String interfaceName;

    /** SOURCE/MASTER/WRITEBACK */
    private String category;

    /** HTTP 方法 */
    private String method;

    /** 接口路径 */
    private String path;

    /** 账套 */
    private String accountSet;

    /** U8 操作员账号 */
    private String u8Account;

    /** 是否启用 */
    private Boolean enabled;

    /** 最近测试时间 */
    private LocalDateTime lastTestAt;

    /** 最近测试结果 */
    private String lastTestResult;
}
