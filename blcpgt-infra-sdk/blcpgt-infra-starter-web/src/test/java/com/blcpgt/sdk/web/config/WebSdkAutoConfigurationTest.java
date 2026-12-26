package com.blcpgt.sdk.web.config;

import com.blcpgt.sdk.web.infra.advice.GlobalExceptionHandler;
import com.blcpgt.sdk.web.infra.filter.TraceIdFilter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link WebSdkAutoConfiguration} 自動裝配條件測試
 *
 * @author blcpgt
 * @since 1.0.0
 */
@DisplayName("WebSdkAutoConfiguration 自動裝配測試")
class WebSdkAutoConfigurationTest {

    private final WebApplicationContextRunner webContextRunner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(WebSdkAutoConfiguration.class));

    private final ApplicationContextRunner nonWebContextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(WebSdkAutoConfiguration.class));

    /**
     * Feature: Servlet Web 環境預設自動裝配
     * Scenario: 在 Servlet Web 應用中載入 WebSdkAutoConfiguration 且未調整設定
     * Given 預設 WebApplicationContextRunner
     * When 啟動容器
     * Then 應自動註冊 TraceIdFilter 與 GlobalExceptionHandler Bean
     */
    @Test
    @DisplayName("Feature: Web 自動裝配 - Scenario: Servlet 環境預設同時裝配 TraceIdFilter 與 GlobalExceptionHandler")
    void shouldAutoConfigureBeansInServletWebContext() {
        webContextRunner.run(context -> {
            assertThat(context).hasSingleBean(TraceIdFilter.class);
            assertThat(context).hasSingleBean(GlobalExceptionHandler.class);
            assertThat(context.getBean(TraceIdFilter.class).getHeaderName()).isEqualTo("X-Trace-Id");
        });
    }

    /**
     * Feature: 非 Web 環境完全跳過裝配
     * Scenario: 純 Worker / Batch 非 Web 應用載入 WebSdkAutoConfiguration
     * Given 一般 ApplicationContextRunner (非 Servlet 環境)
     * When 啟動容器
     * Then 不應註冊 TraceIdFilter 或 GlobalExceptionHandler
     */
    @Test
    @DisplayName("Feature: Web 自動裝配 - Scenario: 非 Web 環境自動跳過裝配")
    void shouldSkipAutoConfigurationInNonWebContext() {
        nonWebContextRunner.run(context -> {
            assertThat(context).doesNotHaveBean(TraceIdFilter.class);
            assertThat(context).doesNotHaveBean(GlobalExceptionHandler.class);
        });
    }

    /**
     * Feature: 細粒度開關與客製標頭名稱
     * Scenario: 透過屬性關閉 exception-handler 並自訂 trace.header-name
     * Given blcpgt.web.exception-handler.enabled=false 且 blcpgt.web.trace.header-name=X-Req-Id
     * When 啟動 Servlet 容器
     * Then 僅應註冊客製標頭之 TraceIdFilter，不註冊 GlobalExceptionHandler
     */
    @Test
    @DisplayName("Feature: Web 自動裝配 - Scenario: 支援子開關與自訂 TraceId 標頭名稱")
    void shouldRespectSubFeatureTogglesAndCustomHeaderName() {
        webContextRunner
                .withPropertyValues(
                        "blcpgt.web.exception-handler.enabled=false",
                        "blcpgt.web.trace.header-name=X-Req-Id"
                )
                .run(context -> {
                    assertThat(context).hasSingleBean(TraceIdFilter.class);
                    assertThat(context.getBean(TraceIdFilter.class).getHeaderName()).isEqualTo("X-Req-Id");
                    assertThat(context).doesNotHaveBean(GlobalExceptionHandler.class);
                });
    }
}
