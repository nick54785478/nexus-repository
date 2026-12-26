package com.blcpgt.sdk.core.exception;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("BaseException 核心例外測試")
class BaseExceptionTest {

    @Test
    @DisplayName("自訂錯誤代碼與訊息")
    void testCodeAndMessage() {
        BaseException ex = new BaseException(400, "自定義錯誤");
        assertEquals(400, ex.getCode());
        assertEquals("自定義錯誤", ex.getMessage());
        assertNull(ex.getTraceId());
    }

    @Test
    @DisplayName("自訂錯誤代碼、訊息與 traceId")
    void testCodeMessageAndTraceId() {
        BaseException ex = new BaseException(500, "內部崩潰", "trace-xyz");
        assertEquals(500, ex.getCode());
        assertEquals("內部崩潰", ex.getMessage());
        assertEquals("trace-xyz", ex.getTraceId());
    }

    @Test
    @DisplayName("以 CommonErrorCode 建構異常")
    void testWithCommonErrorCode() {
        BaseException ex = new BaseException(CommonErrorCode.NOT_FOUND);
        assertEquals(404, ex.getCode());
        assertEquals("找不到目標資源", ex.getMessage());
        assertNull(ex.getTraceId());

        BaseException exWithTrace = new BaseException(CommonErrorCode.FORBIDDEN, "trace-123");
        assertEquals(403, exWithTrace.getCode());
        assertEquals("存取權限不足", exWithTrace.getMessage());
        assertEquals("trace-123", exWithTrace.getTraceId());
    }
}
