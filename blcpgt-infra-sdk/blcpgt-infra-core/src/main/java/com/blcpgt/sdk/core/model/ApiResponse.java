package com.blcpgt.sdk.core.model;

import java.io.Serializable;
import java.time.Instant;

/**
 * 企業級統一 API 響應封裝外殼
 * 零框架依賴，100% 純 Java (JDK 21) Serializable 契約
 */
public class ApiResponse<T> implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 業務狀態碼 (例如: 200, 40001, 50000) */
    private int code;

    /** 響應訊息或錯誤原因 */
    private String message;

    /** 分布式全鏈路追蹤 ID (透傳自 MDC / W3C TraceContext) */
    private String traceId;

    /** 響應時間戳記 (Epoch Millis) */
    private long timestamp;

    /** 核心業務承載資料 Payload */
    private T data;

    public ApiResponse() {
        this.timestamp = Instant.now().toEpochMilli();
    }

    public ApiResponse(int code, String message, String traceId, long timestamp, T data) {
        this.code = code;
        this.message = message;
        this.traceId = traceId;
        this.timestamp = timestamp;
        this.data = data;
    }

    public static <T> ApiResponse<T> success(T data) {
        return success(data, null);
    }

    public static <T> ApiResponse<T> success(T data, String traceId) {
        return new ApiResponse<>(200, "SUCCESS", traceId, Instant.now().toEpochMilli(), data);
    }

    public static <T> ApiResponse<T> failure(int code, String message, String traceId) {
        return new ApiResponse<>(code, message, traceId, Instant.now().toEpochMilli(), null);
    }

    public int getCode() {
        return code;
    }

    public void setCode(int code) {
        this.code = code;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getTraceId() {
        return traceId;
    }

    public void setTraceId(String traceId) {
        this.traceId = traceId;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }

    public T getData() {
        return data;
    }

    public void setData(T data) {
        this.data = data;
    }
}
