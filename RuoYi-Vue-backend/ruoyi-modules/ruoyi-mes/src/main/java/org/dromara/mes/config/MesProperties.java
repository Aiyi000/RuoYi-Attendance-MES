package org.dromara.mes.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * MES 配置（mes.*）。U8 适配层默认 mock 模拟模式，不连接真实账套；
 * http 模式对接未来 C# U8 接口服务，密钥只经环境变量注入。
 */
@Data
@ConfigurationProperties(prefix = "mes")
public class MesProperties {

    private U8 u8 = new U8();
    /** 是否允许工序超报（累计报工超过计划量），默认关 */
    private boolean allowOverReport = false;

    @Data
    public static class U8 {
        /** mock 模拟 / http 真接口服务 */
        private String mode = "mock";
        /** C# U8 接口服务地址（http 模式），如 http://192.168.1.10:8088 */
        private String baseUrl = "";
        /** 接口密钥（环境变量 MES_U8_API_KEY 注入，勿写进配置文件） */
        private String apiKey = "";
        /** 账套名 */
        private String accountSet = "";
        /** U8 操作员账号（回写以此身份登录 U8） */
        private String account = "";
        /** mock 回写随机失败率 0~1，验证重试链路用，默认 0 */
        private double mockFailRate = 0.0;
        /** 回写最大重试次数 */
        private int maxRetry = 5;
    }
}
