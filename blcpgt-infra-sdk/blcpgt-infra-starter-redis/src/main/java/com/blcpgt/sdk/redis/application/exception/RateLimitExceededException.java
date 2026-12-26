package com.blcpgt.sdk.redis.application.exception;

import com.blcpgt.sdk.core.exception.BaseException;
import com.blcpgt.sdk.core.exception.CommonErrorCode;

/**
 * 分散式限流觸發異常 (Rate Limit Exceeded Exception)
 * <p>
 * <b>【架構定位】</b><br>
 * 繼承純 Java 核心契約 {@link BaseException}，當 {@code RateLimiter.executeWithRateLimit(...)}
 * 判定當前時間視窗內令牌已耗盡時拋出，統一回應業務層流量保護狀態碼。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
public class RateLimitExceededException extends BaseException {

    private final String rateLimitKey;

    /**
     * 建立觸發限流保護異常
     *
     * @param rateLimitKey 觸發限流之邏輯鍵名
     * @param message      異常說明訊息
     */
    public RateLimitExceededException(String rateLimitKey, String message) {
        super(CommonErrorCode.TOO_MANY_REQUESTS.getCode(), message);
        this.rateLimitKey = rateLimitKey;
    }

    /**
     * 取得觸發限流之邏輯鍵名
     *
     * @return 限流鍵名
     */
    public String getRateLimitKey() {
        return rateLimitKey;
    }
}
