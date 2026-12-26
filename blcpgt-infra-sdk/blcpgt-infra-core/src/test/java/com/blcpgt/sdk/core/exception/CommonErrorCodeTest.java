package com.blcpgt.sdk.core.exception;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("CommonErrorCode 列舉測試")
class CommonErrorCodeTest {

    @Test
    @DisplayName("驗證常見 HTTP 語意錯誤代碼值")
    void testEnumValues() {
        assertEquals(200, CommonErrorCode.SUCCESS.getCode());
        assertEquals("操作成功", CommonErrorCode.SUCCESS.getMessage());

        assertEquals(400, CommonErrorCode.BAD_REQUEST.getCode());
        assertEquals(401, CommonErrorCode.UNAUTHORIZED.getCode());
        assertEquals(403, CommonErrorCode.FORBIDDEN.getCode());
        assertEquals(404, CommonErrorCode.NOT_FOUND.getCode());
        assertEquals(500, CommonErrorCode.INTERNAL_SERVER_ERROR.getCode());
        assertEquals(503, CommonErrorCode.SERVICE_UNAVAILABLE.getCode());
    }

    @Test
    @DisplayName("valueOf 與 values 運作正常")
    void testValueOf() {
        CommonErrorCode code = CommonErrorCode.valueOf("BAD_REQUEST");
        assertEquals(CommonErrorCode.BAD_REQUEST, code);
        assertTrue(CommonErrorCode.values().length >= 7);
    }
}
