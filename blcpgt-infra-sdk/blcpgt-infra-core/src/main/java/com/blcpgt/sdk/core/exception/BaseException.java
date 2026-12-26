package com.blcpgt.sdk.core.exception;

/**
 * 系統基礎非受檢異常 (Unchecked Exception)
 * 100% 純 Java (JDK 21)
 */
public class BaseException extends RuntimeException {

    private final int code;
    private final String traceId;

    public BaseException(int code, String message) {
        super(message);
        this.code = code;
        this.traceId = null;
    }

    public BaseException(int code, String message, String traceId) {
        super(message);
        this.code = code;
        this.traceId = traceId;
    }

    public BaseException(CommonErrorCode errorCode) {
        super(errorCode.getMessage());
        this.code = errorCode.getCode();
        this.traceId = null;
    }

    public BaseException(CommonErrorCode errorCode, String traceId) {
        super(errorCode.getMessage());
        this.code = errorCode.getCode();
        this.traceId = traceId;
    }

    public int getCode() {
        return code;
    }

    public String getTraceId() {
        return traceId;
    }
}
