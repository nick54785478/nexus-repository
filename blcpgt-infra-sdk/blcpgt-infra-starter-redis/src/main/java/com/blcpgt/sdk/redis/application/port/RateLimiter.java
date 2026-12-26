package com.blcpgt.sdk.redis.application.port;

import com.blcpgt.sdk.redis.application.exception.RateLimitExceededException;

import java.time.Duration;
import java.util.function.Supplier;

/**
 * 分散式令牌桶限流介面 (Public SDK Port — 基於 Redisson {@code RRateLimiter})
 * <p>
 * <b>【架構定位】</b><br>
 * 封裝分散式跨節點限流判定，適用於 API 防刷、簡訊／驗證碼發送頻率限制與下游保護。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
public interface RateLimiter {

    /**
     * 嘗試在指定時間視窗內取得 1 枚令牌
     *
     * @param key        限流邏輯鍵名（如 {@code sms:0912345678} 或 {@code api:create-order:user1001}）
     * @param maxPermits 單一時間視窗內允許之最大通過次數（必須大於 0）
     * @param window     時間視窗長度（必須大於 0）
     * @return {@code true} 表示獲得令牌放行；{@code false} 表示觸發限流拒絕
     */
    boolean tryAcquire(String key, long maxPermits, Duration window);

    /**
     * 受限流保護之執行模板（超限自動拋出 {@link RateLimitExceededException}）
     *
     * @param key        限流邏輯鍵名
     * @param maxPermits 單一時間視窗最大通過次數
     * @param window     時間視窗長度
     * @param action     放行後欲執行之業務邏輯
     * @param <T>        業務回傳值型別
     * @return 業務邏輯回傳結果
     * @throws RateLimitExceededException 觸發限流時拋出
     */
    default <T> T executeWithRateLimit(String key, long maxPermits, Duration window, Supplier<T> action) {
        if (!tryAcquire(key, maxPermits, window)) {
            throw new RateLimitExceededException(key, "請求過於頻繁，已觸發限流保護: " + key);
        }
        return action.get();
    }

    /**
     * 無回傳值重載：受限流保護之執行模板
     *
     * @param key        限流邏輯鍵名
     * @param maxPermits 單一時間視窗最大通過次數
     * @param window     時間視窗長度
     * @param action     放行後欲執行之無回傳業務邏輯
     * @throws RateLimitExceededException 觸發限流時拋出
     */
    default void executeWithRateLimit(String key, long maxPermits, Duration window, Runnable action) {
        executeWithRateLimit(key, maxPermits, window, () -> {
            action.run();
            return null;
        });
    }
}
