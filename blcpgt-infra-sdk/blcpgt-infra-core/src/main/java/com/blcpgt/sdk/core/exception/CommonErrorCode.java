package com.blcpgt.sdk.core.exception;

/**
 * 通用常用錯誤代碼定義
 * 100% 純 Java (JDK 21)
 */
public enum CommonErrorCode {

    SUCCESS(200, "操作成功"),
    BAD_REQUEST(400, "請求參數錯誤"),
    UNAUTHORIZED(401, "尚未登入或認證無效"),
    FORBIDDEN(403, "存取權限不足"),
    NOT_FOUND(404, "找不到目標資源"),
    TOO_MANY_REQUESTS(429, "請求過於頻繁，請稍後再試"),
    INTERNAL_SERVER_ERROR(500, "系統內部執行異常"),
    SERVICE_UNAVAILABLE(503, "底層服務暫時無法連線");

    private final int code;
    private final String message;

    CommonErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }

    public int getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }
}
