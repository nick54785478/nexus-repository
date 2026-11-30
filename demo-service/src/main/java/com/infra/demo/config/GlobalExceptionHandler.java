package com.infra.demo.config;

import com.infra.common.exception.BaseException;
import com.infra.common.exception.CommonErrorCode;
import com.infra.common.model.ApiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 全域異常處理器 (Global Exception Handler)
 * <p>
 * 遵循六角架構規範，攔截領域層與應用層例外，統一包裝為中台標準 {@link ApiResponse} 契約回傳。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BaseException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> handleBaseException(BaseException ex) {
        log.warn("[業務異常] Code=[{}], Message=[{}]", ex.getCode(), ex.getMessage());
        return ApiResponse.failure(ex.getCode(), ex.getMessage(), ex.getTraceId());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> handleIllegalArgumentException(IllegalArgumentException ex) {
        log.warn("[參數校驗異常] Message=[{}]", ex.getMessage());
        return ApiResponse.failure(CommonErrorCode.BAD_REQUEST.getCode(), ex.getMessage(), null);
    }

    @ExceptionHandler(IllegalStateException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ApiResponse<Void> handleIllegalStateException(IllegalStateException ex) {
        log.warn("[狀態衝突異常] Message=[{}]", ex.getMessage());
        return ApiResponse.failure(CommonErrorCode.BAD_REQUEST.getCode(), ex.getMessage(), null);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ApiResponse<Void> handleNoResourceFoundException(NoResourceFoundException ex) {
        log.debug("[靜態資源未找到] ResourcePath=[{}]", ex.getResourcePath());
        return ApiResponse.failure(CommonErrorCode.NOT_FOUND.getCode(), ex.getMessage(), null);
    }

    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ApiResponse<Void> handleException(Exception ex) {
        log.error("[系統未知異常] ", ex);
        return ApiResponse.failure(CommonErrorCode.INTERNAL_SERVER_ERROR.getCode(), "系統內部未知錯誤，請聯繫管理員", null);
    }
}
