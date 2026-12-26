package com.blcpgt.sdk.jpa.config;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

import java.util.Optional;

/**
 * JPA SDK 自動審計與基礎設施自動裝配入口 (Auto-Configuration Entrypoint)
 * <p>
 * <b>【設計原則】</b><br>
 * 直接採用 Spring Data JPA 原生 {@link AuditorAware} 介面，不額外包裝使用者上下文 SPI，
 * 確保 {@code blcpgt-infra-starter-jpa} 專注於關聯式資料庫持久化與自動審計職責。<br>
 * 當下游微服務尚未自訂 {@link AuditorAware} Bean 時，自動提供預設系統帳號（預設 {@code SYSTEM}）；
 * 下游僅需宣告任意名稱之 {@code AuditorAware<String>} Bean 即可無縫接管審計操作者來源。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "blcpgt.jpa.audit", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(JpaSdkProperties.class)
@EnableJpaAuditing
public class JpaSdkAutoConfiguration {

    private static final String FALLBACK_SYSTEM_USER = "SYSTEM";

    /**
     * 註冊預設的 Spring Data JPA {@link AuditorAware}（當下游未自訂任何 {@link AuditorAware} Bean 時生效）
     *
     * @param properties JPA SDK 外部化配置屬性
     * @return 預設審計操作者解析器（若設定值為空白則安全兜底為 {@value #FALLBACK_SYSTEM_USER}）
     */
    @Bean
    @ConditionalOnMissingBean(AuditorAware.class)
    public AuditorAware<String> blcpgtAuditorAware(JpaSdkProperties properties) {
        String configuredUser = properties.getAudit().getDefaultUser();
        String defaultAuditor = (configuredUser != null && !configuredUser.isBlank())
                ? configuredUser
                : FALLBACK_SYSTEM_USER;
        return () -> Optional.of(defaultAuditor);
    }
}
