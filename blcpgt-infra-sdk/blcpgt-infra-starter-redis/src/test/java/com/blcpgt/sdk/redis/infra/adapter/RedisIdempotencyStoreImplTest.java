package com.blcpgt.sdk.redis.infra.adapter;

import com.blcpgt.sdk.redis.config.RedisSdkProperties;
import com.blcpgt.sdk.redis.infra.support.RedisKeyPrefixResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link RedisIdempotencyStoreImpl} 單元測試
 *
 * @author blcpgt
 * @since 1.0.0
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RedisIdempotencyStoreImpl (Redisson StringCodec SET NX PX 冪等防重) 單元測試")
class RedisIdempotencyStoreImplTest {

    @Mock
    private RedissonClient redissonClient;

    @Mock
    private RBucket<String> bucket;

    private RedisIdempotencyStoreImpl idempotencyStore;

    @BeforeEach
    void setUp() {
        idempotencyStore = new RedisIdempotencyStoreImpl(
                redissonClient,
                new RedisKeyPrefixResolver("order-service"),
                new RedisSdkProperties()
        );
    }

    /**
     * Feature: 原子搶佔冪等鍵與重複請求攔截
     * Scenario: 首次呼叫 tryAcquire 回傳 true，第二次重複呼叫回傳 false
     * Given RBucket(StringCodec).setIfAbsent 依序回傳 true、false
     * When 連續呼叫 tryAcquire("evt-001")
     * Then 首次應採用預設 24h TTL 回傳 true；第二次回傳 false
     */
    @Test
    @DisplayName("Feature: 冪等防重 - Scenario: 首次搶佔成功並使用預設 24h TTL，重複請求回傳 false")
    void shouldAcquireOnceAndRejectDuplicate() {
        when(redissonClient.<String>getBucket("order-service:idem:evt-001", StringCodec.INSTANCE))
                .thenReturn(bucket);
        when(bucket.setIfAbsent("1", Duration.ofHours(24))).thenReturn(true, false);

        assertThat(idempotencyStore.tryAcquire("evt-001")).isTrue();
        assertThat(idempotencyStore.tryAcquire("evt-001")).isFalse();
    }

    /**
     * Feature: 冪等鍵查詢與異常主動釋放
     * Scenario: 透過 exists() 檢查狀態，並於業務失敗時呼叫 release() 刪除鍵值以允許重試
     * Given RBucket.isExists 回傳 true
     * When 呼叫 exists("evt-002") 與 release("evt-002")
     * Then exists 應回傳 true 且 release 應刪除對應命名空間鍵值
     */
    @Test
    @DisplayName("Feature: 冪等防重 - Scenario: 支援 exists 查詢與 release 主動釋放以允許重試")
    void shouldCheckExistsAndReleaseKey() {
        when(redissonClient.<String>getBucket("order-service:idem:evt-002", StringCodec.INSTANCE))
                .thenReturn(bucket);
        when(bucket.isExists()).thenReturn(true);

        assertThat(idempotencyStore.exists("evt-002")).isTrue();
        idempotencyStore.release("evt-002");
        verify(bucket).delete();
    }
}
