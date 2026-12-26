package com.blcpgt.sdk.web.infra.advice;

import com.blcpgt.sdk.core.constant.TraceConstants;
import com.blcpgt.sdk.core.exception.BaseException;
import com.blcpgt.sdk.core.exception.CommonErrorCode;
import com.blcpgt.sdk.core.model.ApiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 統一全域異常處理器 (Web SDK Global Exception Handler)
 * <p>
 * <b>【架構定位】</b><br>
 * 攔截領域層、應用層與 Web MVC 例外，統一包裝為核心標準契約 {@link ApiResponse}，
 * 並自動從當前執行緒 {@link MDC} 補齊 {@code traceId}，確保所有錯誤回應皆可對應至完整請求鏈路。
 * 下游微服務若需客製錯誤映射，可自行註冊 {@code GlobalExceptionHandler} Bean 覆蓋，
 * 或設定 {@code blcpgt.web.exception-handler.enabled=false} 關閉自動裝配。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * 處理繼承 {@link BaseException} 之標準領域與業務例外
     *
     * @param ex 業務異常
     * @return 標準失敗回應（優先使用例外內含 {@code traceId}，為空時退回 MDC）
     */
    @ExceptionHandler(BaseException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> handleBaseException(BaseException ex) {
        String traceId = resolveTraceId(ex.getTraceId());
        log.warn("[Web-SDK 業務異常] Code=[{}], Message=[{}], TraceId=[{}]", ex.getCode(), ex.getMessage(), traceId);
        return ApiResponse.failure(ex.getCode(), ex.getMessage(), traceId);
    }

    /**
     * 處理參數校驗異常
     *
     * @param ex 非法參數異常
     * @return 400 標準失敗回應
     */
    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> handleIllegalArgumentException(IllegalArgumentException ex) {
        String traceId = resolveTraceId(null);
        log.warn("[Web-SDK 參數校驗異常] Message=[{}], TraceId=[{}]", ex.getMessage(), traceId);
        return ApiResponse.failure(CommonErrorCode.BAD_REQUEST.getCode(), ex.getMessage(), traceId);
    }

    /**
     * 處理業務狀態衝突異常
     *
     * @param ex 非法狀態異常
     * @return 409 標準失敗回應
     */
    @ExceptionHandler(IllegalStateException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ApiResponse<Void> handleIllegalStateException(IllegalStateException ex) {
        String traceId = resolveTraceId(null);
        log.warn("[Web-SDK 狀態衝突異常] Message=[{}], TraceId=[{}]", ex.getMessage(), traceId);
        return ApiResponse.failure(CommonErrorCode.BAD_REQUEST.getCode(), ex.getMessage(), traceId);
    }

    /**
     * 處理靜態資源或路由未找到異常
     *
     * @param ex 找不到資源異常
     * @return 404 標準失敗回應
     */
    @ExceptionHandler(NoResourceFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ApiResponse<Void> handleNoResourceFoundException(NoResourceFoundException ex) {
        String traceId = resolveTraceId(null);
        log.debug("[Web-SDK 靜態資源未找到] ResourcePath=[{}], TraceId=[{}]", ex.getResourcePath(), traceId);
        return ApiResponse.failure(CommonErrorCode.NOT_FOUND.getCode(), ex.getMessage(), traceId);
    }

    /**
     * 兜底處理未預期系統異常
     *
     * @param ex 未預期例外
     * @return 500 標準失敗回應
     */
    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ApiResponse<Void> handleException(Exception ex) {
        String traceId = resolveTraceId(null);
        log.error("[Web-SDK 系統未知異常] TraceId=[{}]", traceId, ex);
        return ApiResponse.failure(CommonErrorCode.INTERNAL_SERVER_ERROR.getCode(), "系統內部未知錯誤，請聯繫管理員", traceId);
    }

    private String resolveTraceId(String explicitTraceId) {
        if (explicitTraceId != null && !explicitTraceId.isBlank()) {
            return explicitTraceId;
        }
        String mdcTraceId = MDC.get(TraceConstants.MDC_TRACE_ID_KEY);
        return (mdcTraceId != null && !mdcTraceId.isBlank()) ? mdcTraceId : null;
    }
}
