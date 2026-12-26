package com.infra.redis.infrastructure.adapter;

import com.blcpgt.sdk.redis.application.port.CacheOperator;
import com.blcpgt.sdk.redis.application.port.DistributedLockOperator;
import com.blcpgt.sdk.redis.application.port.IdempotencyStore;
import com.blcpgt.sdk.redis.application.port.RateLimiter;
import com.blcpgt.sdk.redis.config.RedisSdkProperties;
import com.blcpgt.sdk.redis.infra.support.RedisKeyPrefixResolver;
import com.infra.redis.application.contract.HotItemGottenResult;
import com.infra.redis.application.contract.RedisSdkStatusGottenResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.util.Optional;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link RedisSampleGatewayAdapter} 出站適配器單元測試
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RedisSampleGatewayAdapter Outbound Adapter 單元測試")
class RedisSampleGatewayAdapterTest {

    @Mock
    private DistributedLockOperator distributedLockOperator;

    @Mock
    private RateLimiter rateLimiter;

    @Mock
    private CacheOperator cacheOperator;

    @Mock
    private IdempotencyStore idempotencyStore;

    private RedisSampleGatewayAdapter adapter;

    @BeforeEach
    void setUp() {
        RedisSdkProperties properties = new RedisSdkProperties();
        adapter = new RedisSampleGatewayAdapter(
                distributedLockOperator,
                rateLimiter,
                cacheOperator,
                idempotencyStore,
                properties,
                new RedisKeyPrefixResolver("demo-service")
        );
    }

    /**
     * Feature: 出站適配器完整委派至 blcpgt-infra-starter-redis 四大 Port
     * Scenario: 呼叫鎖、限流、快取與冪等方法皆正確轉發至對應 SDK Port
     * Given 注入四大 Redis SDK Port Mock 實例
     * When 依序呼叫 Adapter 各封裝方法
     * Then 應精準委派至 DistributedLockOperator、RateLimiter、CacheOperator 與 IdempotencyStore
     */
    @Test
    @DisplayName("Feature: Redis Outbound Adapter - Scenario: 精準委派至 SDK 四大 Port")
    @SuppressWarnings("unchecked")
    void shouldDelegateAllOperationsToRedisSdkPorts() {
        when(distributedLockOperator.executeWithLock(eq("k1"), eq(Duration.ofSeconds(3)), any(Supplier.class)))
                .thenReturn("WATCHDOG");
        when(distributedLockOperator.executeWithLock(eq("k2"), eq(Duration.ofSeconds(2)), eq(Duration.ofSeconds(5)), any(Supplier.class)))
                .thenReturn("FIXED");
        when(distributedLockOperator.executeWithFairLock(eq("k3"), eq(Duration.ofSeconds(3)), any(Supplier.class)))
                .thenReturn("FAIR");
        when(cacheOperator.get("stock:1", Integer.class)).thenReturn(Optional.of(8));
        when(rateLimiter.tryAcquire("rl:1", 3L, Duration.ofSeconds(10))).thenReturn(true);
        when(rateLimiter.executeWithRateLimit(eq("rl:2"), eq(1L), eq(Duration.ofSeconds(5)), any(Supplier.class)))
                .thenReturn("OK");
        when(idempotencyStore.tryAcquire("idem:1", Duration.ofSeconds(60))).thenReturn(true);
        HotItemGottenResult item = new HotItemGottenResult("I1", "Item", true, 1L, "ok");
        when(cacheOperator.getOrLoadWithLock(eq("hot:I1"), eq(HotItemGottenResult.class), any(Duration.class), any(Duration.class), any(Supplier.class)))
                .thenReturn(item);

        assertThat(adapter.executeWithWatchdogLock("k1", Duration.ofSeconds(3), () -> "WATCHDOG")).isEqualTo("WATCHDOG");
        assertThat(adapter.executeWithFixedLeaseLock("k2", Duration.ofSeconds(2), Duration.ofSeconds(5), () -> "FIXED")).isEqualTo("FIXED");
        assertThat(adapter.executeWithFairLock("k3", Duration.ofSeconds(3), () -> "FAIR")).isEqualTo("FAIR");

        adapter.saveStock("stock:1", 10, Duration.ofMinutes(5));
        verify(cacheOperator).set("stock:1", 10, Duration.ofMinutes(5));
        assertThat(adapter.getStock("stock:1")).contains(8);

        assertThat(adapter.tryAcquireRateLimit("rl:1", 3L, Duration.ofSeconds(10))).isTrue();
        assertThat(adapter.executeWithRateLimit("rl:2", 1L, Duration.ofSeconds(5), () -> "OK")).isEqualTo("OK");

        assertThat(adapter.tryAcquireIdempotency("idem:1", Duration.ofSeconds(60))).isTrue();
        adapter.releaseIdempotency("idem:1");
        verify(idempotencyStore).release("idem:1");

        assertThat(adapter.getOrLoadHotItemWithLock("hot:I1", Duration.ofSeconds(60), Duration.ofSeconds(3), () -> item))
                .isEqualTo(item);

        RedisSdkStatusGottenResult status = adapter.getSdkStatus();
        assertThat(status.enabled()).isTrue();
        assertThat(status.keyPrefix()).isEqualTo("demo-service");
        assertThat(status.lockWatchdogTimeout()).isEqualTo("PT30S");
        assertThat(status.lockAdapter()).isNotBlank();
    }
}
