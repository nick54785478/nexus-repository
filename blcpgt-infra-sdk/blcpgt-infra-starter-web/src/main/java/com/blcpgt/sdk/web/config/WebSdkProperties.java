package com.blcpgt.sdk.web.config;

import com.blcpgt.sdk.core.constant.TraceConstants;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Web MVC SDK 外部化配置屬性 ({@code blcpgt.web.*})
 * <p>
 * 控制 HTTP 全鏈路追蹤過濾器 ({@code TraceIdFilter}) 與全域異常攔截器 ({@code GlobalExceptionHandler})
 * 之開關與標頭名稱。下游微服務可透過 {@code application.yml} 精細控制是否啟用各項功能。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
@Data
@ConfigurationProperties(prefix = "blcpgt.web")
public class WebSdkProperties {

    /**
     * 是否啟用 Web SDK 自動裝配總開關 (預設: true)
     */
    private boolean enabled = true;

    /**
     * HTTP 全鏈路追蹤過濾器配置
     */
    private Trace trace = new Trace();

    /**
     * 全域異常攔截器配置
     */
    private ExceptionHandler exceptionHandler = new ExceptionHandler();

    /**
     * TraceId 追蹤過濾器細部屬性 ({@code blcpgt.web.trace.*})
     */
    @Data
    public static class Trace {

        /**
         * 是否啟用 {@code TraceIdFilter} (預設: true)
         */
        private boolean enabled = true;

        /**
         * HTTP 請求與回應傳遞追蹤碼之標頭鍵名 (預設: {@value TraceConstants#TRACE_ID_HEADER})
         */
        private String headerName = TraceConstants.TRACE_ID_HEADER;

        /**
         * 是否將解析後之追蹤碼回寫至 HTTP Response Header (預設: true)
         */
        private boolean writeResponseHeader = true;
    }

    /**
     * 全域異常處理器細部屬性 ({@code blcpgt.web.exception-handler.*})
     */
    @Data
    public static class ExceptionHandler {

        /**
         * 是否啟用統一 {@code GlobalExceptionHandler} 自動裝配 (預設: true)
         */
        private boolean enabled = true;
    }
}
