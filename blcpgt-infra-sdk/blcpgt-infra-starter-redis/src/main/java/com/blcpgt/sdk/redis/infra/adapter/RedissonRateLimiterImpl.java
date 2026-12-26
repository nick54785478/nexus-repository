package com.blcpgt.sdk.redis.infra.adapter;

import com.blcpgt.sdk.redis.application.port.RateLimiter;
import com.blcpgt.sdk.redis.infra.support.RedisKeyPrefixResolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RRateLimiter;
import org.redisson.api.RateType;
import org.redisson.api.RedissonClient;

import java.time.Duration;
import java.util.Objects;

/**
 * {@link RateLimiter} 之 Redisson 4.x 令牌桶實作類別 (SDK Outbound Adapter)
 * <p>
 * <b>【架構定位】</b><br>
 * 封裝 {@link RedissonClient#getRateLimiter(String)}，採全域模式（{@link RateType#OVERALL}）
 * 跨節點共享速率配額，並透過 {@link RedisKeyPrefixResolver} 自動套用 {@code <prefix>:ratelimit:} 命名空間隔離。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
@Slf4j
@RequiredArgsConstructor
public class RedissonRateLimiterImpl implements RateLimiter {

    /**
     * Redisson 4.x 用戶端實例
     */
    private final RedissonClient redissonClient;

    /**
     * 全域 Key 命名空間前綴解析器
     */
    private final RedisKeyPrefixResolver keyPrefixResolver;

    /**
     * 嘗試在指定時間視窗內取得 1 枚全域令牌
     *
     * @param key        限流邏輯鍵名，不可為空
     * @param maxPermits 單一時間視窗內最大允許次數，必須大於 0
     * @param window     時間視窗長度，必須大於 0
     * @return {@code true} 表示取得令牌放行；{@code false} 表示觸發限流拒絕
     */
    @Override
    public boolean tryAcquire(String key, long maxPermits, Duration window) {
        // 1. 檢核限流參數合法性並組裝含命名空間前綴之鍵名
        validateParameters(maxPermits, window);
        String fullKey = keyPrefixResolver.rateLimitKey(key);

        // 2. 初始化令牌桶速率（僅首次鍵不存在時生效，已存在時為輕量無副作用操作）並嘗試取得 1 枚令牌
        RRateLimiter limiter = redissonClient.getRateLimiter(fullKey);
        limiter.trySetRate(RateType.OVERALL, maxPermits, window);
        boolean permitted = limiter.tryAcquire();

        if (!permitted) {
            log.warn("[Redis-RateLimiter] 觸發分散式限流保護: Key=[{}], MaxPermits=[{}], Window=[{}]",
                    fullKey, maxPermits, window);
        } else {
            log.debug("[Redis-RateLimiter] 限流檢查放行: Key=[{}]", fullKey);
        }
        return permitted;
    }

    /**
     * 檢核限流配額與視窗參數合法性
     *
     * @param maxPermits 最大通過次數
     * @param window     時間視窗長度
     */
    private void validateParameters(long maxPermits, Duration window) {
        if (maxPermits <= 0) {
            throw new IllegalArgumentException("maxPermits 必須大於 0，當前值: " + maxPermits);
        }
        Objects.requireNonNull(window, "時間視窗 (window) 不得為 null");
        if (window.isZero() || window.isNegative()) {
            throw new IllegalArgumentException("時間視窗 (window) 必須大於 0");
        }
    }
}
