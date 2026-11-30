package com.infra.jpa.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JPA Starter 參數配置定義
 * 遵循外部化配置原則，各微服務於 application.yml 自由覆蓋
 */
@Data
@ConfigurationProperties(prefix = "infra.jpa")
public class InfraJpaProperties {

    /** 是否啟用 JPA 模組自動配置 */
    private boolean enabled = true;

    /** 審計配置 */
    private Audit audit = new Audit();

    @Data
    public static class Audit {
        /** 是否啟用 Spring Data JPA 自動審計 (CreatedAt, UpdatedAt, CreatedBy, UpdatedBy) */
        private boolean enabled = true;
    }
}
