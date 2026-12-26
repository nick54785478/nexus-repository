package com.blcpgt.sdk.core.constant;

import java.util.UUID;

/**
 * 全鏈路追蹤標準常數與工具 (Pure Java Trace Constants)
 * <p>
 * <b>【架構定位】</b><br>
 * 放置於純 Java 核心模組 {@code blcpgt-infra-core}，作為跨 Starter（Web、Kafka、RabbitMQ）
 * 統一引用之單一真實來源（Single Source of Truth），確保 HTTP 標頭、MQ 標頭與 SLF4J MDC 鍵名完全一致，
 * 且維持零 Spring / 零 Servlet 依賴。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
public final class TraceConstants {

    /**
     * 全鏈路追蹤識別碼於 HTTP / Kafka / AMQP 標頭之標準鍵名
     */
    public static final String TRACE_ID_HEADER = "X-Trace-Id";

    /**
     * SLF4J MDC 執行緒上下文之追蹤識別碼標準鍵名
     */
    public static final String MDC_TRACE_ID_KEY = "traceId";

    private TraceConstants() {
        throw new UnsupportedOperationException("TraceConstants 為純常數工具類，禁止實例化");
    }

    /**
     * 產生標準 32 碼無連字號之全鏈路追蹤識別碼
     *
     * @return 32 碼小寫十六進位 UUID 字串
     */
    public static String generateTraceId() {
        return UUID.randomUUID().toString().replace("-", "");
    }
}
