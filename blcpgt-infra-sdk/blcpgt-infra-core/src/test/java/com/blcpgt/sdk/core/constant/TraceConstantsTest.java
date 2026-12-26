package com.blcpgt.sdk.core.constant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * {@link TraceConstants} 單元測試
 *
 * @author blcpgt
 * @since 1.0.0
 */
@DisplayName("TraceConstants 核心追蹤常數與生成工具測試")
class TraceConstantsTest {

    /**
     * Feature: 核心追蹤常數與 UUID 生成規範
     * Scenario: 驗證標準標頭名稱、MDC 鍵名以及 generateTraceId() 產出格式
     * Given 引入 blcpgt-infra-core 之 TraceConstants
     * When 讀取常數並連續呼叫兩次 generateTraceId()
     * Then TRACE_ID_HEADER 應為 "X-Trace-Id"、MDC_TRACE_ID_KEY 應為 "traceId"
     *   And 產出之追蹤碼應為長度 32 且互不重複之無連字號字串
     */
    @Test
    @DisplayName("Feature: TraceConstants - Scenario: 驗證追蹤常數定義與 32 碼唯一追蹤碼生成")
    void shouldProvideStandardConstantsAndGenerateUniqueTraceIds() {
        assertEquals("X-Trace-Id", TraceConstants.TRACE_ID_HEADER);
        assertEquals("traceId", TraceConstants.MDC_TRACE_ID_KEY);

        String first = TraceConstants.generateTraceId();
        String second = TraceConstants.generateTraceId();

        assertNotNull(first);
        assertEquals(32, first.length());
        assertEquals(-1, first.indexOf('-'));
        assertNotEquals(first, second);
    }
}
