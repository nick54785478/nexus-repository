package com.blcpgt.sdk.redis.infra.adapter;

import com.blcpgt.sdk.redis.application.exception.LockAcquisitionException;
import com.blcpgt.sdk.redis.config.RedisSdkProperties;
import com.blcpgt.sdk.redis.infra.support.RedisKeyPrefixResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link RedissonDistributedLockOperatorImpl} 單元測試
 *
 * @author blcpgt
 * @since 1.0.0
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RedissonDistributedLockOperatorImpl (Watchdog / 公平鎖 / 安全解鎖) 單元測試")
class RedissonDistributedLockOperatorImplTest {

    @Mock
    private RedissonClient redissonClient;

    @Mock
    private RLock rLock;

    private RedissonDistributedLockOperatorImpl distributedLockOperator;

    @BeforeEach
    void setUp() {
        RedisKeyPrefixResolver resolver = new RedisKeyPrefixResolver("order-service");
        RedisSdkProperties properties = new RedisSdkProperties();
        distributedLockOperator = new RedissonDistributedLockOperatorImpl(redissonClient, resolver, properties);
    }

    /**
     * Feature: Redisson Watchdog 自動續期模式加鎖與安全解鎖
     * Scenario: 不傳入 leaseTime 時以 leaseTime=-1 啟動 Watchdog，執行完畢後校驗持有者再解鎖
     * Given redissonClient.getLock("order-service:lock:stock:1001") 回傳成功加鎖之 RLock
     * When 呼叫 executeWithLock("stock:1001", Duration.ofSeconds(2), () -> "OK")
     * Then 應呼叫 tryLock(2000, -1, MILLISECONDS)，回傳 "OK" 並於 finally 安全呼叫 unlock()
     */
    @Test
    @DisplayName("Feature: 分散式鎖 - Scenario: Watchdog 模式傳入 leaseTime=-1 並於 finally 安全解鎖")
    void shouldExecuteWithWatchdogLockAndUnlockSafely() throws InterruptedException {
        when(redissonClient.getLock("order-service:lock:stock:1001")).thenReturn(rLock);
        when(rLock.tryLock(2000L, -1L, TimeUnit.MILLISECONDS)).thenReturn(true);
        when(rLock.isLocked()).thenReturn(true);
        when(rLock.isHeldByCurrentThread()).thenReturn(true);

        String result = distributedLockOperator.executeWithLock("stock:1001", Duration.ofSeconds(2), () -> "OK");

        assertThat(result).isEqualTo("OK");
        verify(rLock).tryLock(2000L, -1L, TimeUnit.MILLISECONDS);
        verify(rLock).unlock();
    }

    /**
     * Feature: 顯式固定租約模式與公平鎖模式
     * Scenario: 傳入 leaseTime 時關閉 Watchdog；呼叫 executeWithFairLock 時取得公平鎖
     * Given 模擬一般鎖與公平鎖皆成功加鎖
     * When 分別呼叫固定租約重載與公平鎖方法
     * Then 前者應呼叫 tryLock(1000, 5000, MILLISECONDS)；後者應呼叫 getFairLock 並使用 Watchdog
     */
    @Test
    @DisplayName("Feature: 分散式鎖 - Scenario: 支援固定租約模式與公平鎖 Watchdog 模式")
    void shouldSupportFixedLeaseTimeAndFairLock() throws InterruptedException {
        when(redissonClient.getLock("order-service:lock:job:sync")).thenReturn(rLock);
        when(rLock.tryLock(1000L, 5000L, TimeUnit.MILLISECONDS)).thenReturn(true);
        when(rLock.isLocked()).thenReturn(true);
        when(rLock.isHeldByCurrentThread()).thenReturn(true);

        String fixedResult = distributedLockOperator.executeWithLock(
                "job:sync", Duration.ofSeconds(1), Duration.ofSeconds(5), () -> "DONE");
        assertThat(fixedResult).isEqualTo("DONE");
        verify(rLock).tryLock(1000L, 5000L, TimeUnit.MILLISECONDS);

        when(redissonClient.getFairLock("order-service:lock:queue:1")).thenReturn(rLock);
        when(rLock.tryLock(3000L, -1L, TimeUnit.MILLISECONDS)).thenReturn(true);

        String fairResult = distributedLockOperator.executeWithFairLock("queue:1", null, () -> "FAIR");
        assertThat(fairResult).isEqualTo("FAIR");
        verify(redissonClient).getFairLock("order-service:lock:queue:1");
    }

    /**
     * Feature: 搶鎖逾時拋出 LockAcquisitionException 且不誤解鎖
     * Scenario: tryLock 回傳 false 時拋出 LockAcquisitionException 且不應呼叫 unlock()
     * Given tryLock 回傳 false
     * When 呼叫 executeWithLock()
     * Then 應拋出 LockAcquisitionException（錯誤碼 429）且 never 呼叫 unlock()
     */
    @Test
    @DisplayName("Feature: 分散式鎖 - Scenario: 搶鎖失敗拋出 LockAcquisitionException 且不呼叫 unlock")
    void shouldThrowLockAcquisitionExceptionWhenTryLockFails() throws InterruptedException {
        when(redissonClient.getLock("order-service:lock:busy")).thenReturn(rLock);
        when(rLock.tryLock(500L, -1L, TimeUnit.MILLISECONDS)).thenReturn(false);

        LockAcquisitionException ex = assertThrows(LockAcquisitionException.class,
                () -> distributedLockOperator.executeWithLock("busy", Duration.ofMillis(500), () -> "NO"));

        assertThat(ex.getCode()).isEqualTo(429);
        assertThat(ex.getLockKey()).isEqualTo("busy");
        verify(rLock, never()).unlock();
    }

    /**
     * Feature: 鎖已過期或非本執行緒持有時防誤刪防護
     * Scenario: 業務拋錯且鎖已過期 (isHeldByCurrentThread=false) 時，不應呼叫 unlock() 避免誤刪他人鎖
     * Given 加鎖成功但進入 finally 時 isHeldByCurrentThread() 為 false
     * When 業務動作拋出 IllegalStateException
     * Then 應原樣拋出 IllegalStateException 且不呼叫 rLock.unlock()
     */
    @Test
    @DisplayName("Feature: 分散式鎖 - Scenario: 非本執行緒持有時略過 unlock 防誤刪並原樣重拋業務異常")
    void shouldSkipUnlockWhenLockNotHeldByCurrentThread() throws InterruptedException {
        when(redissonClient.getLock("order-service:lock:expired")).thenReturn(rLock);
        when(rLock.tryLock(1000L, 500L, TimeUnit.MILLISECONDS)).thenReturn(true);
        when(rLock.isLocked()).thenReturn(true);
        when(rLock.isHeldByCurrentThread()).thenReturn(false);

        assertThrows(IllegalStateException.class, () -> distributedLockOperator.executeWithLock(
                "expired", Duration.ofSeconds(1), Duration.ofMillis(500), () -> {
                    throw new IllegalStateException("業務執行異常");
                }));

        verify(rLock, never()).unlock();
    }
}
