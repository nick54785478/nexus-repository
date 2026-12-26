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
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
        SampleBusinessException(int code, String message, String traceId) {
            super(code, message, traceId);
        }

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
     * Then HTTP 狀態碼應為 400，且回傳 ApiResponse 應含錯誤碼 400、錯誤訊息與 traceId="trace-web-001"
     */
    @Test
    @DisplayName("Feature: GlobalExceptionHandler - Scenario: BaseException 自動退避讀取 MDC traceId")
    void shouldHandleBaseExceptionAndFallbackToMdcTraceId() {
        MDC.put(TraceConstants.MDC_TRACE_ID_KEY, "trace-web-001");
        SampleBusinessException ex = new SampleBusinessException("任務狀態非法", null);

        ResponseEntity<ApiResponse<Void>> entity = handler.handleBaseException(ex);

        assertThat(entity.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(entity.getBody()).isNotNull();
        assertThat(entity.getBody().getCode()).isEqualTo(CommonErrorCode.BAD_REQUEST.getCode());
        assertThat(entity.getBody().getMessage()).isEqualTo("任務狀態非法");
        assertThat(entity.getBody().getTraceId()).isEqualTo("trace-web-001");
    }

    /**
     * Feature: BaseException 動態 HTTP 狀態碼映射
     * Scenario: 當 BaseException 攜帶 429 / 404 或自訂多位數業務碼時，正確映射 HTTP 狀態碼
     * Given 依序拋出錯誤碼 429 (限流/搶鎖逾時)、404 (資源不存在) 與自訂業務碼 40001 之 BaseException
     * When 呼叫 handleBaseException()
     * Then 429 與 404 應直接映射為 HTTP 429 / 404；自訂碼 40001 應退回 HTTP 400 並保留原業務碼 40001
     */
    @Test
    @DisplayName("Feature: GlobalExceptionHandler - Scenario: BaseException 依錯誤碼動態映射 HTTP 429 / 404 / 退回 400")
    void shouldMapBaseExceptionErrorCodeToMatchingHttpStatus() {
        MDC.put(TraceConstants.MDC_TRACE_ID_KEY, "trace-web-status");

        ResponseEntity<ApiResponse<Void>> tooMany = handler.handleBaseException(
                new SampleBusinessException(CommonErrorCode.TOO_MANY_REQUESTS.getCode(), "搶鎖逾時", null));
        ResponseEntity<ApiResponse<Void>> notFound = handler.handleBaseException(
                new SampleBusinessException(CommonErrorCode.NOT_FOUND.getCode(), "查無任務", null));
        ResponseEntity<ApiResponse<Void>> customBiz = handler.handleBaseException(
                new SampleBusinessException(40001, "自訂業務校驗失敗", null));

        assertThat(tooMany.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(tooMany.getBody()).isNotNull();
        assertThat(tooMany.getBody().getCode()).isEqualTo(429);
        assertThat(tooMany.getBody().getMessage()).isEqualTo("搶鎖逾時");

        assertThat(notFound.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(notFound.getBody()).isNotNull();
        assertThat(notFound.getBody().getCode()).isEqualTo(404);

        assertThat(customBiz.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(customBiz.getBody()).isNotNull();
        assertThat(customBiz.getBody().getCode()).isEqualTo(40001);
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
