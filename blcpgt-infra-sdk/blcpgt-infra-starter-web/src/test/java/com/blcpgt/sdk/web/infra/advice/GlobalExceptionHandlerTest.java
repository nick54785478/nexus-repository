package com.blcpgt.sdk.web.infra.advice;

import com.blcpgt.sdk.core.constant.TraceConstants;
import com.blcpgt.sdk.core.exception.BaseException;
import com.blcpgt.sdk.core.exception.CommonErrorCode;
import com.blcpgt.sdk.core.model.ApiResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpMethod;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link GlobalExceptionHandler} 單元測試
 *
 * @author blcpgt
 * @since 1.0.0
 */
@DisplayName("GlobalExceptionHandler 全域異常處理器單元測試")
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    static class SampleBusinessException extends BaseException {
        SampleBusinessException(String message, String traceId) {
            super(CommonErrorCode.BAD_REQUEST.getCode(), message, traceId);
        }
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    /**
     * Feature: BaseException 統一封裝與 TraceId 退避讀取 MDC
     * Scenario: 當 BaseException 未顯式攜帶 traceId 時，自動自 MDC 補齊至 ApiResponse
     * Given MDC 包含 traceId="trace-web-001"，且拋出 traceId 為 null 的 SampleBusinessException
     * When 呼叫 handleBaseException()
     * Then 回傳 ApiResponse 應含錯誤碼 400、錯誤訊息與 traceId="trace-web-001"
     */
    @Test
    @DisplayName("Feature: GlobalExceptionHandler - Scenario: BaseException 自動退避讀取 MDC traceId")
    void shouldHandleBaseExceptionAndFallbackToMdcTraceId() {
        MDC.put(TraceConstants.MDC_TRACE_ID_KEY, "trace-web-001");
        SampleBusinessException ex = new SampleBusinessException("任務狀態非法", null);

        ApiResponse<Void> response = handler.handleBaseException(ex);

        assertThat(response.getCode()).isEqualTo(CommonErrorCode.BAD_REQUEST.getCode());
        assertThat(response.getMessage()).isEqualTo("任務狀態非法");
        assertThat(response.getTraceId()).isEqualTo("trace-web-001");
    }

    /**
     * Feature: 常見標準例外與系統未知例外統一封裝
     * Scenario: 處理 IllegalArgumentException、IllegalStateException、NoResourceFoundException 與 Exception
     * Given MDC 包含 traceId="trace-web-002"
     * When 依序呼叫各異常處理方法
     * Then 皆應回傳對應錯誤碼之 ApiResponse 且攜帶相同 traceId
     */
    @Test
    @DisplayName("Feature: GlobalExceptionHandler - Scenario: 統一包裝參數、狀態、404 與系統未知異常")
    void shouldHandleStandardAndUnexpectedExceptions() {
        MDC.put(TraceConstants.MDC_TRACE_ID_KEY, "trace-web-002");

        ApiResponse<Void> badArg = handler.handleIllegalArgumentException(new IllegalArgumentException("參數不可為空"));
        ApiResponse<Void> conflict = handler.handleIllegalStateException(new IllegalStateException("重複提交"));
        ApiResponse<Void> notFound = handler.handleNoResourceFoundException(
                new NoResourceFoundException(HttpMethod.GET, "/missing", "/missing"));
        ApiResponse<Void> unknown = handler.handleException(new RuntimeException("boom"));

        assertThat(badArg.getCode()).isEqualTo(CommonErrorCode.BAD_REQUEST.getCode());
        assertThat(badArg.getTraceId()).isEqualTo("trace-web-002");
        assertThat(conflict.getCode()).isEqualTo(CommonErrorCode.BAD_REQUEST.getCode());
        assertThat(notFound.getCode()).isEqualTo(CommonErrorCode.NOT_FOUND.getCode());
        assertThat(unknown.getCode()).isEqualTo(CommonErrorCode.INTERNAL_SERVER_ERROR.getCode());
        assertThat(unknown.getTraceId()).isEqualTo("trace-web-002");
    }
}
