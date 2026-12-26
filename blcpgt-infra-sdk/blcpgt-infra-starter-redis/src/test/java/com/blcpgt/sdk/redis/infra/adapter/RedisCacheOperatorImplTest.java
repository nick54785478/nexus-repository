package com.blcpgt.sdk.redis.infra.adapter;

import com.blcpgt.sdk.redis.application.port.DistributedLockOperator;
import com.blcpgt.sdk.redis.config.RedisSdkProperties;
import com.blcpgt.sdk.redis.infra.support.RedisKeyPrefixResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.redisson.api.RAtomicLong;
import org.redisson.api.RBucket;
import org.redisson.api.RKeys;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.beans.factory.ObjectProvider;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link RedisCacheOperatorImpl} 單元測試
 *
 * @author blcpgt
 * @since 1.0.0
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RedisCacheOperatorImpl (Redisson StringCodec 純 JSON / TTL Jitter / 防穿透 / 防擊穿) 單元測試")
class RedisCacheOperatorImplTest {

    @Mock
    private RedissonClient redissonClient;

    @Mock
    private RBucket<String> bucket;

    @Mock
    private RAtomicLong atomicLong;

    @Mock
    private RKeys keys;

    @Mock
    private ObjectProvider<DistributedLockOperator> distributedLockOperatorProvider;

    @Mock
    private DistributedLockOperator distributedLockOperator;

    private ObjectMapper objectMapper;
    private RedisSdkProperties properties;
    private RedisCacheOperatorImpl cacheOperator;

    record ProductDto(Long id, String name) {
    }

    @BeforeEach
    void setUp() {
        objectMapper = JsonMapper.builder().build();
        properties = new RedisSdkProperties();
        cacheOperator = new RedisCacheOperatorImpl(
                redissonClient,
                objectMapper,
                new RedisKeyPrefixResolver("order-service"),
                properties,
                distributedLockOperatorProvider
        );
    }

    /**
     * Feature: 純 JSON 寫入與隨機 TTL Jitter 防雪崩
     * Scenario: 呼叫 set() 寫入 Record 物件時以 Redisson StringCodec 純 JSON 儲存並施加 0% ~ +10% TTL 抖動
     * Given ttlJitterPercent=10 且 baseTtl=100s
     * When 呼叫 set("product:1001", ProductDto, Duration.ofSeconds(100))
     * Then Redis 應透過 StringCodec 寫入純 JSON（不含 @class）且實際 TTL 介於 100s ~ 110s 之間
     */
    @Test
    @DisplayName("Feature: Redis 快取 - Scenario: 純 JSON 序列化寫入並施加 TTL 隨機抖動防雪崩")
    void shouldWritePureJsonWithTtlJitter() {
        when(redissonClient.<String>getBucket("order-service:cache:product:1001", StringCodec.INSTANCE))
                .thenReturn(bucket);
        ProductDto product = new ProductDto(1001L, "機械鍵盤");

        cacheOperator.set("product:1001", product, Duration.ofSeconds(100));

        ArgumentCaptor<String> jsonCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Duration> ttlCaptor = ArgumentCaptor.forClass(Duration.class);
        verify(bucket).set(jsonCaptor.capture(), ttlCaptor.capture());

        assertThat(jsonCaptor.getValue()).contains("\"id\":1001").contains("機械鍵盤").doesNotContain("@class");
        assertThat(ttlCaptor.getValue())
                .isGreaterThanOrEqualTo(Duration.ofSeconds(100))
                .isLessThanOrEqualTo(Duration.ofSeconds(110));
    }

    /**
     * Feature: 泛型 TypeReference 反序列化與空值佔位防穿透
     * Scenario: 支援 List<ProductDto> 讀取；當 getOrLoad 查無資料時寫入空值佔位並攔截後續回源
     * Given Redis 儲存 List<ProductDto> JSON 與空值佔位符
     * When 呼叫 get(..., TypeReference) 與 getOrLoad()
     * Then 泛型清單應正確還原；空值佔位命中時直接回傳 null 不觸發 loader
     */
    @Test
    @DisplayName("Feature: Redis 快取 - Scenario: 支援 TypeReference 泛型反序列化與空值佔位防穿透")
    void shouldSupportTypeReferenceAndCacheNullValuesAgainstPenetration() {
        String listJson = objectMapper.writeValueAsString(List.of(new ProductDto(1L, "A"), new ProductDto(2L, "B")));
        when(redissonClient.<String>getBucket("order-service:cache:products:hot", StringCodec.INSTANCE))
                .thenReturn(bucket);
        when(bucket.get()).thenReturn(listJson);

        Optional<List<ProductDto>> hotList = cacheOperator.get("products:hot", new TypeReference<>() {});
        assertThat(hotList).isPresent();
        assertThat(hotList.get()).hasSize(2).extracting(ProductDto::name).containsExactly("A", "B");

        // 首次查無資料 -> 寫入空值佔位
        when(redissonClient.<String>getBucket("order-service:cache:product:missing", StringCodec.INSTANCE))
                .thenReturn(bucket);
        when(bucket.get()).thenReturn(null, RedisCacheOperatorImpl.NULL_PLACEHOLDER);
        AtomicInteger dbCalls = new AtomicInteger(0);

        ProductDto first = cacheOperator.getOrLoad("product:missing", ProductDto.class, Duration.ofMinutes(5), () -> {
            dbCalls.incrementAndGet();
            return null;
        });
        assertThat(first).isNull();
        verify(bucket).set(RedisCacheOperatorImpl.NULL_PLACEHOLDER, Duration.ofSeconds(30));

        // 第二次命中空值佔位 -> 直接攔截不回源
        ProductDto second = cacheOperator.getOrLoad("product:missing", ProductDto.class, Duration.ofMinutes(5), () -> {
            dbCalls.incrementAndGet();
            return new ProductDto(99L, "不應被呼叫");
        });
        assertThat(second).isNull();
        assertThat(dbCalls.get()).isEqualTo(1);
    }

    /**
     * Feature: getOrLoadWithLock 防熱點 Key 擊穿 Double-Check 驗證
     * Scenario: 首次未命中進入鎖後，Double-Check 發現前序執行緒已回填快取，直接返回不重複查 DB
     * Given 首次 get 回傳 null，進鎖後第二次 get 回傳有效 JSON
     * When 呼叫 getOrLoadWithLock()
     * Then 應透過 DistributedLockOperator 搶鎖、Double-Check 命中且 loader 呼叫次數為 0
     */
    @Test
    @DisplayName("Feature: Redis 快取 - Scenario: getOrLoadWithLock Double-Check 命中時免除重複回源")
    @SuppressWarnings("unchecked")
    void shouldSkipLoaderWhenDoubleCheckHitsInGetOrLoadWithLock() {
        String cachedJson = objectMapper.writeValueAsString(new ProductDto(77L, "熱點商品"));
        when(redissonClient.<String>getBucket("order-service:cache:product:77", StringCodec.INSTANCE))
                .thenReturn(bucket);
        when(bucket.get()).thenReturn(null, cachedJson);
        when(distributedLockOperatorProvider.getIfAvailable()).thenReturn(distributedLockOperator);
        when(distributedLockOperator.executeWithLock(eq("cache-load:product:77"), eq(Duration.ofSeconds(2)), any(Supplier.class)))
                .thenAnswer(inv -> ((Supplier<?>) inv.getArgument(2)).get());

        AtomicInteger loaderCalls = new AtomicInteger(0);
        ProductDto result = cacheOperator.getOrLoadWithLock(
                "product:77", ProductDto.class, Duration.ofMinutes(10), Duration.ofSeconds(2),
                () -> {
                    loaderCalls.incrementAndGet();
                    return new ProductDto(77L, "DB版本");
                });

        assertThat(result.name()).isEqualTo("熱點商品");
        assertThat(loaderCalls.get()).isZero();
    }

    /**
     * Feature: 原子計數器首次建立自動設定過期時間與批次刪除
     * Scenario: increment 首次建立 (回傳值等於 delta) 時設定 ttlIfAbsent，並支援多鍵批次刪除
     * Given RAtomicLong.addAndGet 回傳 1L (delta=1L) 且 RKeys.delete 回傳 2L
     * When 呼叫 increment("login:fail:u1", 1L, Duration.ofMinutes(15)) 與 delete(List.of("k1", "k2"))
     * Then 應自動呼叫 expire 設定 15 分鐘過期時間並正確回傳刪除筆數 2
     */
    @Test
    @DisplayName("Feature: Redis 快取 - Scenario: increment 首次建立自動套用過期時間並支援批次刪除")
    void shouldSetExpireOnFirstIncrement() {
        when(redissonClient.getAtomicLong("order-service:cache:login:fail:u1")).thenReturn(atomicLong);
        when(atomicLong.addAndGet(1L)).thenReturn(1L);
        when(redissonClient.getKeys()).thenReturn(keys);
        when(keys.delete("order-service:cache:k1", "order-service:cache:k2")).thenReturn(2L);

        long count = cacheOperator.increment("login:fail:u1", 1L, Duration.ofMinutes(15));
        long deleted = cacheOperator.delete(List.of("k1", "k2"));

        assertThat(count).isEqualTo(1L);
        assertThat(deleted).isEqualTo(2L);
        verify(atomicLong).expire(Duration.ofMinutes(15));
    }
}
