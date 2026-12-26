package com.blcpgt.sdk.web.infra.filter;

import com.blcpgt.sdk.core.constant.TraceConstants;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link TraceIdFilter} 單元測試
 *
 * @author blcpgt
 * @since 1.0.0
 */
@DisplayName("TraceIdFilter 全鏈路追蹤過濾器單元測試")
class TraceIdFilterTest {

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    /**
     * Feature: HTTP 請求自動生成全鏈路 TraceId 並注入 MDC
     * Scenario: 當請求未攜帶 X-Trace-Id 標頭時自動產生 32 碼追蹤碼並於結束後清理 MDC
     * Given 建立預設配置之 TraceIdFilter 與不含 X-Trace-Id 標頭的請求
     * When 執行 doFilter()
     * Then FilterChain 期間 MDC 應包含 32 碼 traceId 且 Response Header 同步回寫該值
     *   And Filter 結束後 MDC 不殘留 traceId
     */
    @Test
    @DisplayName("Feature: TraceIdFilter - Scenario: 未帶標頭時自動產生 32 碼追蹤碼並清理 MDC")
    void shouldGenerateTraceIdWhenHeaderMissing() throws Exception {
        TraceIdFilter filter = new TraceIdFilter();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/demo");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> captured = new AtomicReference<>();

        FilterChain chain = (req, res) -> captured.set(MDC.get(TraceConstants.MDC_TRACE_ID_KEY));
        filter.doFilter(request, response, chain);

        assertThat(captured.get()).isNotBlank().hasSize(32);
        assertThat(response.getHeader(TraceConstants.TRACE_ID_HEADER)).isEqualTo(captured.get());
        assertThat(MDC.get(TraceConstants.MDC_TRACE_ID_KEY)).isNull();
    }

    /**
     * Feature: HTTP 請求透傳自訂標頭並控制是否回寫 Response Header
     * Scenario: 當設定自訂標頭 X-Correlation-Id 且關閉回寫時，沿用上游值但不寫入 Response Header
     * Given 建立 headerName="X-Correlation-Id"、writeResponseHeader=false 之 TraceIdFilter
     *   And 請求攜帶 X-Correlation-Id="corr-999"
     * When 執行 doFilter()
     * Then FilterChain 期間 MDC traceId 應為 "corr-999"，但 Response Header 不應寫入該標頭
     */
    @Test
    @DisplayName("Feature: TraceIdFilter - Scenario: 支援自訂標頭名稱與關閉 Response Header 回寫")
    void shouldSupportCustomHeaderAndDisableResponseHeaderWrite() throws Exception {
        TraceIdFilter filter = new TraceIdFilter("X-Correlation-Id", false);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/demo");
        request.addHeader("X-Correlation-Id", "corr-999");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> captured = new AtomicReference<>();

        FilterChain chain = (req, res) -> captured.set(MDC.get(TraceConstants.MDC_TRACE_ID_KEY));
        filter.doFilter(request, response, chain);

        assertThat(captured.get()).isEqualTo("corr-999");
        assertThat(response.getHeader("X-Correlation-Id")).isNull();
        assertThat(MDC.get(TraceConstants.MDC_TRACE_ID_KEY)).isNull();
    }
}
