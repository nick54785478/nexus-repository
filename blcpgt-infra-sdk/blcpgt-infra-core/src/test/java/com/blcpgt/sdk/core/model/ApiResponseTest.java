package com.blcpgt.sdk.core.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("ApiResponse 統一契約單元測試")
class ApiResponseTest {

    @Test
    @DisplayName("驗證成功響應封裝與 TraceId 透傳")
    void shouldCreateSuccessResponseWithTraceId() {
        String testData = "Hello Infra";
        String traceId = "trace-123456";

        ApiResponse<String> response = ApiResponse.success(testData, traceId);

        assertNotNull(response);
        assertEquals(200, response.getCode());
        assertEquals("SUCCESS", response.getMessage());
        assertEquals(testData, response.getData());
        assertEquals(traceId, response.getTraceId());
        assertTrue(response.getTimestamp() > 0);
    }

    @Test
    @DisplayName("驗證失敗響應封裝")
    void shouldCreateFailureResponse() {
        String traceId = "trace-err-789";
        ApiResponse<Void> response = ApiResponse.failure(40001, "Invalid Parameter", traceId);

        assertNotNull(response);
        assertEquals(40001, response.getCode());
        assertEquals("Invalid Parameter", response.getMessage());
        assertEquals(traceId, response.getTraceId());
        assertNull(response.getData());
    }
}
