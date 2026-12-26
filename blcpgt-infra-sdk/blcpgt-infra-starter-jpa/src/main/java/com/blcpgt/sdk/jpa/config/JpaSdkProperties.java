package com.blcpgt.sdk.jpa.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JPA SDK 外部化配置屬性 ({@code blcpgt.jpa.*})
 *
 * @author blcpgt
 * @since 1.0.0
 */
@Data
@ConfigurationProperties(prefix = "blcpgt.jpa")
public class JpaSdkProperties {

    /**
     * 是否啟用 JPA SDK 自動配置 (預設: true)
     */
    private boolean enabled = true;

    /**
     * 自動審計相關配置
     */
    private Audit audit = new Audit();

    @Data
    public static class Audit {
        /**
         * 是否啟用 Spring Data JPA 自動審計 (CreatedAt, UpdatedAt, CreatedBy, UpdatedBy)
         */
        private boolean enabled = true;

        /**
         * 無登入上下文時預設填入的審計帳號 (預設: SYSTEM)
         */
        private String defaultUser = "SYSTEM";
    }
}
