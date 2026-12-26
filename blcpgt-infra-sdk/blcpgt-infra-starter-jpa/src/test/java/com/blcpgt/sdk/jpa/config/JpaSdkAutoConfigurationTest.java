package com.blcpgt.sdk.jpa.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.mapping.JpaMetamodelMappingContext;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * {@link JpaSdkAutoConfiguration} 自動裝配測試
 *
 * @author blcpgt
 * @since 1.0.0
 */
@DisplayName("JpaSdkAutoConfiguration 自動裝配測試")
class JpaSdkAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(JpaSdkAutoConfiguration.class))
            .withUserConfiguration(MockJpaMappingConfig.class);

    @Configuration
    static class MockJpaMappingConfig {
        @Bean(name = "jpaMappingContext")
        public JpaMetamodelMappingContext jpaMappingContext() {
            return mock(JpaMetamodelMappingContext.class);
        }
    }

    @Configuration
    static class CustomAuditorAwareConfig {
        @Bean
        public AuditorAware<String> securityAuditorAware() {
            return () -> Optional.of("alice");
        }
    }

    /**
     * Feature: JPA 自動審計預設裝配
     * Scenario: 啟用自動審計並配置 default-user="SCHEDULER" 時裝配預設 AuditorAware
     * Given blcpgt.jpa.audit.default-user=SCHEDULER
     * When 啟動容器
     * Then 應註冊單一 AuditorAware Bean 且回傳 Optional.of("SCHEDULER")
     */
    @Test
    @DisplayName("Feature: JPA 自動審計 - Scenario: 預設啟用時裝配 blcpgtAuditorAware 並套用 default-user")
    @SuppressWarnings("unchecked")
    void shouldAutoConfigureDefaultAuditorAwareWhenAuditEnabled() {
        contextRunner
                .withPropertyValues("blcpgt.jpa.audit.default-user=SCHEDULER")
                .run(context -> {
                    assertThat(context).hasSingleBean(JpaSdkProperties.class);
                    assertThat(context).hasSingleBean(AuditorAware.class);

                    AuditorAware<String> auditorAware = context.getBean(AuditorAware.class);
                    assertThat(auditorAware.getCurrentAuditor()).isEqualTo(Optional.of("SCHEDULER"));
                });
    }

    /**
     * Feature: JPA 預設審計帳號空白兜底防護
     * Scenario: 當 default-user 設為空白字串時安全回退至 "SYSTEM"
     * Given blcpgt.jpa.audit.default-user="   "
     * When 啟動容器
     * Then AuditorAware 應安全回傳 Optional.of("SYSTEM")
     */
    @Test
    @DisplayName("Feature: JPA 自動審計 - Scenario: default-user 為空白時兜底回傳 SYSTEM")
    @SuppressWarnings("unchecked")
    void shouldFallbackToSystemWhenDefaultUserIsBlank() {
        contextRunner
                .withPropertyValues("blcpgt.jpa.audit.default-user=   ")
                .run(context -> {
                    AuditorAware<String> auditorAware = context.getBean(AuditorAware.class);
                    assertThat(auditorAware.getCurrentAuditor()).isEqualTo(Optional.of("SYSTEM"));
                });
    }

    /**
     * Feature: 下游自訂原生 Spring Data AuditorAware 覆蓋
     * Scenario: 下游宣告任意名稱之 AuditorAware<String> Bean（如 securityAuditorAware）時自動讓位
     * Given 容器內註冊自訂 securityAuditorAware 回傳 "alice"
     * When 啟動容器
     * Then SDK 預設 blcpgtAuditorAware 不應註冊，容器僅保留自訂 AuditorAware 並回傳 "alice"
     */
    @Test
    @DisplayName("Feature: JPA 自動審計 - Scenario: 下游自訂原生 AuditorAware Bean 時自動讓位")
    @SuppressWarnings("unchecked")
    void shouldBackOffWhenCustomAuditorAwareExists() {
        contextRunner
                .withUserConfiguration(CustomAuditorAwareConfig.class)
                .run(context -> {
                    assertThat(context).hasSingleBean(AuditorAware.class);
                    assertThat(context).doesNotHaveBean("blcpgtAuditorAware");

                    AuditorAware<String> auditorAware = context.getBean(AuditorAware.class);
                    assertThat(auditorAware.getCurrentAuditor()).isEqualTo(Optional.of("alice"));
                });
    }

    /**
     * Feature: JPA 自動審計停用開關
     * Scenario: 設定 blcpgt.jpa.audit.enabled=false 時不裝配 AuditorAware Bean
     * Given blcpgt.jpa.audit.enabled=false
     * When 啟動容器
     * Then 容器不應註冊 AuditorAware Bean
     */
    @Test
    @DisplayName("Feature: JPA 自動審計 - Scenario: 關閉開關時不裝配審計 Bean")
    void shouldNotAutoConfigureWhenAuditDisabled() {
        contextRunner
                .withPropertyValues("blcpgt.jpa.audit.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(AuditorAware.class));
    }
}
