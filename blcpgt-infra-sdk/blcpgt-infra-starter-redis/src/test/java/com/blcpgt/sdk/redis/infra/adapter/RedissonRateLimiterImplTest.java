package com.blcpgt.sdk.redis.infra.adapter;

import com.blcpgt.sdk.redis.application.exception.RateLimitExceededException;
import com.blcpgt.sdk.redis.infra.support.RedisKeyPrefixResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.redisson.api.RRateLimiter;
import org.redisson.api.RateType;
import org.redisson.api.RedissonClient;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link RedissonRateLimiterImpl} 單元測試
 *
 * @author blcpgt
 * @since 1.0.0
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RedissonRateLimiterImpl (令牌桶限流) 單元測試")
class RedissonRateLimiterImplTest {

    @Mock
    private RedissonClient redissonClient;

    @Mock
    private RRateLimiter rRateLimiter;

    private RedissonRateLimiterImpl rateLimiter;

    @BeforeEach
    void setUp() {
        rateLimiter = new RedissonRateLimiterImpl(redissonClient, new RedisKeyPrefixResolver("order-service"));
    }

    /**
     * Feature: Redisson 分散式令牌桶放行與超限異常
     * Scenario: 有餘量時放行執行業務邏輯；超限時拋出 RateLimitExceededException (429)
     * Given RRateLimiter 首次 tryAcquire 回傳 true，第二次回傳 false
     * When 連續兩次呼叫 executeWithRateLimit("sms:0912", 5, Duration.ofMinutes(1), ...)
     * Then 首次應執行並回傳 "SENT"；第二次應拋出 RateLimitExceededException 且錯誤碼為 429
     */
    @Test
    @DisplayName("Feature: 分散式限流 - Scenario: 放行與超限拋出 RateLimitExceededException")
    void shouldPermitWithinQuotaAndThrowWhenExceeded() {
        when(redissonClient.getRateLimiter("order-service:ratelimit:sms:0912")).thenReturn(rRateLimiter);
        when(rRateLimiter.tryAcquire()).thenReturn(true, false);

        String result = rateLimiter.executeWithRateLimit("sms:0912", 5L, Duration.ofMinutes(1), () -> "SENT");
        assertThat(result).isEqualTo("SENT");
        verify(rRateLimiter).trySetRate(RateType.OVERALL, 5L, Duration.ofMinutes(1));

        RateLimitExceededException ex = assertThrows(RateLimitExceededException.class,
                () -> rateLimiter.executeWithRateLimit("sms:0912", 5L, Duration.ofMinutes(1), () -> "BLOCKED"));
        assertThat(ex.getCode()).isEqualTo(429);
        assertThat(ex.getRateLimitKey()).isEqualTo("sms:0912");
    }

    /**
     * Feature: 限流參數合法性檢核
     * Scenario: 傳入非正數 maxPermits 或 window 時快速失敗
     * Given maxPermits=0 或 window=Duration.ZERO
     * When 呼叫 tryAcquire()
     * Then 應拋出 IllegalArgumentException
     */
    @Test
    @DisplayName("Feature: 分散式限流 - Scenario: 非法配額或時間視窗快速失敗")
    void shouldRejectInvalidRateParameters() {
        assertThrows(IllegalArgumentException.class, () -> rateLimiter.tryAcquire("k", 0L, Duration.ofSeconds(1)));
        assertThrows(IllegalArgumentException.class, () -> rateLimiter.tryAcquire("k", 5L, Duration.ZERO));
    }
}
