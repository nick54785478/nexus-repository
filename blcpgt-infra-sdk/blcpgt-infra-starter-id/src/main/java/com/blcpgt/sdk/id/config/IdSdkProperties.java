package com.blcpgt.sdk.id.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 分散式 ID 與流水號發號器 SDK 外部化配置屬性 ({@code blcpgt.id.*})
 *
 * @author blcpgt
 * @since 1.0.0
 */
@Data
@ConfigurationProperties(prefix = "blcpgt.id")
public class IdSdkProperties {

    /**
     * 雪花演算法相關配置
     */
    private SnowflakeProperties snowflake = new SnowflakeProperties();

    /**
     * 資料庫取號鎖流水號相關配置
     */
    private SequenceProperties sequence = new SequenceProperties();

    @Data
    public static class SnowflakeProperties {
        /**
         * 是否啟用自適應 MAC/PID 指紋推算 (預設 true)
         */
        private boolean autoFingerprint = true;

        /**
         * 顯式指定之工作機器節點 ID (0 ~ 31)
         */
        private Long workerId;

        /**
         * 顯式指定之資料中心機房 ID (0 ~ 31)
         */
        private Long datacenterId;
    }

    @Data
    public static class SequenceProperties {
        /**
         * 是否啟用基於資料庫的業務流水號生成器 (預設 true)
         */
        private boolean enabled = true;

        /**
         * 預設租戶識別標識 (未傳入租戶時使用)
         */
        private String defaultTenantId = "DEFAULT";
    }
}
