package org.dromara.mes.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** MES 模块装配：配置属性 + 定时任务（U8 同步、回写队列扫描）。 */
@Configuration
@EnableScheduling
@EnableConfigurationProperties(MesProperties.class)
public class MesModuleConfig {
}
