package com.blcpgt.sdk.web.config;

import com.blcpgt.sdk.web.infra.advice.GlobalExceptionHandler;
import com.blcpgt.sdk.web.infra.filter.TraceIdFilter;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Web MVC SDK 自動裝配入口類別
 * <p>
 * 僅在 Servlet Web 應用環境下啟用（{@link ConditionalOnWebApplication.Type#SERVLET}），
 * 確保純 Worker / Batch / WebFlux 等非 Servlet 微服務完全不受影響。
 * 自動註冊：
 * <ul>
 *   <li>{@link TraceIdFilter}：HTTP 全鏈路追蹤碼 MDC 注入與回寫過濾器</li>
 *   <li>{@link GlobalExceptionHandler}：統一 {@code ApiResponse} 錯誤回應攔截器</li>
 * </ul>
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "blcpgt.web", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(WebSdkProperties.class)
public class WebSdkAutoConfiguration {

    /**
     * 註冊 HTTP 全鏈路追蹤過濾器
     *
     * @param properties Web SDK 外部化配置屬性
     * @return {@link TraceIdFilter}
     */
    @Bean
    @ConditionalOnMissingBean(TraceIdFilter.class)
    @ConditionalOnProperty(prefix = "blcpgt.web.trace", name = "enabled", havingValue = "true", matchIfMissing = true)
    public TraceIdFilter traceIdFilter(WebSdkProperties properties) {
        return new TraceIdFilter(
                properties.getTrace().getHeaderName(),
                properties.getTrace().isWriteResponseHeader()
        );
    }

    /**
     * 註冊統一全域異常處理器
     *
     * @return {@link GlobalExceptionHandler}
     */
    @Bean
    @ConditionalOnMissingBean(GlobalExceptionHandler.class)
    @ConditionalOnProperty(prefix = "blcpgt.web.exception-handler", name = "enabled", havingValue = "true", matchIfMissing = true)
    public GlobalExceptionHandler globalExceptionHandler() {
        return new GlobalExceptionHandler();
    }
}
