package com.blcpgt.sdk.redis.infra.adapter;

import com.blcpgt.sdk.redis.application.port.CacheOperator;
import com.blcpgt.sdk.redis.application.port.DistributedLockOperator;
import com.blcpgt.sdk.redis.config.RedisSdkProperties;
import com.blcpgt.sdk.redis.infra.support.RedisKeyPrefixResolver;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RAtomicLong;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.beans.factory.ObjectProvider;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

/**
 * {@link CacheOperator} 之預設實作類別 (SDK Outbound Adapter — Redisson {@code StringCodec} + Jackson 3)
 * <p>
 * <b>【架構定位與防護機制】</b><br>
 * 直接透過 {@link RedissonClient} 搭配 {@link StringCodec#INSTANCE} 以純 UTF-8 JSON 字串儲存於 Redis
 * （零 {@code @class} 類別路徑耦合，且完全避開 Spring Data Redis 橋接版本差異），並內建：
 * <ul>
 *   <li><b>防快取雪崩</b>：依 {@code blcpgt.redis.cache.ttl-jitter-percent} 對 TTL 施加隨機正向抖動。</li>
 *   <li><b>防快取穿透</b>：於 {@code getOrLoad} 查無資料時寫入短 TTL 空值佔位標記 {@value #NULL_PLACEHOLDER}。</li>
 *   <li><b>防熱點擊穿</b>：{@link #getOrLoadWithLock} 透過 {@link DistributedLockOperator} 搭配 Double-Check 單飛回源載入。</li>
 * </ul>
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
@Slf4j
public class RedisCacheOperatorImpl implements CacheOperator {

    /**
     * 防止快取穿透之空值佔位標記字串
     */
    static final String NULL_PLACEHOLDER = "__BLCPGT_NULL__";

    /**
     * 防熱點擊穿單飛鎖鍵前綴
     */
    private static final String CACHE_LOAD_LOCK_PREFIX = "cache-load:";

    /**
     * Redisson 用戶端（搭配 {@link StringCodec#INSTANCE} 存取純 UTF-8 JSON）
     */
    private final RedissonClient redissonClient;

    /**
     * Spring 容器單例 Jackson 3 {@link ObjectMapper}
     */
    private final ObjectMapper objectMapper;

    /**
     * 全域 Key 命名空間前綴解析器
     */
    private final RedisKeyPrefixResolver keyPrefixResolver;

    /**
     * Redis SDK 外部化配置屬性
     */
    private final RedisSdkProperties properties;

    /**
     * 可選分散式鎖提供者（供 {@link #getOrLoadWithLock} 單飛互斥使用）
     */
    private final ObjectProvider<DistributedLockOperator> distributedLockOperatorProvider;

    /**
     * 建構快取操作適配器
     *
     * @param redissonClient                  Redisson 用戶端
     * @param objectMapper                    Jackson 3 {@link ObjectMapper}
     * @param keyPrefixResolver               命名空間前綴解析器
     * @param properties                      Redis SDK 配置屬性
     * @param distributedLockOperatorProvider 可選分散式鎖操作器提供者
     */
    public RedisCacheOperatorImpl(
            RedissonClient redissonClient,
            ObjectMapper objectMapper,
            RedisKeyPrefixResolver keyPrefixResolver,
            RedisSdkProperties properties,
            ObjectProvider<DistributedLockOperator> distributedLockOperatorProvider) {
        this.redissonClient = Objects.requireNonNull(redissonClient, "redissonClient 不得為 null");
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper 不得為 null");
        this.keyPrefixResolver = Objects.requireNonNull(keyPrefixResolver, "keyPrefixResolver 不得為 null");
        this.properties = Objects.requireNonNull(properties, "properties 不得為 null");
        this.distributedLockOperatorProvider = distributedLockOperatorProvider;
    }

    /**
     * 將物件序列化為純 JSON 並寫入 Redis（自動套用命名空間前綴與隨機 TTL 抖動）
     *
     * @param key   業務邏輯鍵名
     * @param value 快取值物件，不可為 {@code null}
     * @param ttl   過期時間（為 {@code null} 時採用預設配置）
     */
    @Override
    public void set(String key, Object value, Duration ttl) {
        Objects.requireNonNull(value, "寫入快取之 value 不得為 null");
        String fullKey = keyPrefixResolver.cacheKey(key);
        Duration effectiveTtl = applyJitter(resolveTtl(ttl));
        String json = serialize(fullKey, value);

        stringBucket(fullKey).set(json, effectiveTtl);
        log.debug("[Redis-Cache] 已寫入快取: Key=[{}], EffectiveTTL=[{}ms]", fullKey, effectiveTtl.toMillis());
    }

    /**
     * 讀取並以 Jackson 3 反序列化為指定型別
     *
     * @param key  業務邏輯鍵名
     * @param type 目標類別
     * @param <T>  回傳型別
     * @return 快取命中結果（若未命中或為空值佔位則回傳 {@link Optional#empty()}）
     */
    @Override
    public <T> Optional<T> get(String key, Class<T> type) {
        Objects.requireNonNull(type, "目標型別 (type) 不得為 null");
        String fullKey = keyPrefixResolver.cacheKey(key);
        String raw = stringBucket(fullKey).get();
        if (raw == null || NULL_PLACEHOLDER.equals(raw)) {
            return Optional.empty();
        }
        return Optional.ofNullable(deserialize(fullKey, raw, type));
    }

    /**
     * 讀取並以 Jackson 3 {@link TypeReference} 反序列化為複雜泛型物件
     *
     * @param key     業務邏輯鍵名
     * @param typeRef Jackson 3 泛型參考
     * @param <T>     回傳型別
     * @return 快取命中結果
     */
    @Override
    public <T> Optional<T> get(String key, TypeReference<T> typeRef) {
        Objects.requireNonNull(typeRef, "目標泛型參考 (typeRef) 不得為 null");
        String fullKey = keyPrefixResolver.cacheKey(key);
        String raw = stringBucket(fullKey).get();
        if (raw == null || NULL_PLACEHOLDER.equals(raw)) {
            return Optional.empty();
        }
        return Optional.ofNullable(deserialize(fullKey, raw, typeRef));
    }

    /**
     * Cache-Aside 旁路模式：命中回傳快取；命中空值佔位直接回傳 {@code null}；未命中則回源載入並回填
     *
     * @param key    業務邏輯鍵名
     * @param type   目標型別
     * @param ttl    過期時間
     * @param loader 回源載入器
     * @param <T>    資料型別
     * @return 快取或回源載入結果
     */
    @Override
    public <T> T getOrLoad(String key, Class<T> type, Duration ttl, Supplier<T> loader) {
        Objects.requireNonNull(type, "目標型別 (type) 不得為 null");
        Objects.requireNonNull(loader, "資料載入器 (loader) 不得為 null");

        String fullKey = keyPrefixResolver.cacheKey(key);
        String raw = stringBucket(fullKey).get();
        if (raw != null) {
            // 命中空值佔位符 -> 直接攔截返回 null，避免穿透打向資料庫
            if (NULL_PLACEHOLDER.equals(raw)) {
                log.debug("[Redis-Cache] 命中空值佔位防穿透: Key=[{}]", fullKey);
                return null;
            }
            return deserialize(fullKey, raw, type);
        }

        // 未命中 -> 呼叫回源載入器並寫回快取或空值佔位
        return loadAndPopulate(fullKey, ttl, loader);
    }

    /**
     * 防熱點 Key 擊穿版 Cache-Aside：未命中時透過 {@link DistributedLockOperator} 執行 Double-Check 單飛回源
     *
     * @param key          業務邏輯鍵名
     * @param type         目標型別
     * @param ttl          快取過期時間
     * @param lockWaitTime 單飛搶鎖最長等待時間
     * @param loader       回源載入器
     * @param <T>          資料型別
     * @return 快取或單飛載入結果
     */
    @Override
    public <T> T getOrLoadWithLock(
            String key,
            Class<T> type,
            Duration ttl,
            Duration lockWaitTime,
            Supplier<T> loader) {
        Objects.requireNonNull(type, "目標型別 (type) 不得為 null");
        Objects.requireNonNull(loader, "資料載入器 (loader) 不得為 null");

        // 1. 無鎖快速路徑：命中快取或空值佔位直接返回
        String fullKey = keyPrefixResolver.cacheKey(key);
        String firstRead = stringBucket(fullKey).get();
        if (firstRead != null) {
            return NULL_PLACEHOLDER.equals(firstRead) ? null : deserialize(fullKey, firstRead, type);
        }

        // 2. 若容器未啟用 DistributedLockOperator，優雅降級回普通 getOrLoad
        DistributedLockOperator lockOperator = distributedLockOperatorProvider != null
                ? distributedLockOperatorProvider.getIfAvailable()
                : null;
        if (lockOperator == null) {
            log.warn("[Redis-Cache] DistributedLockOperator 未啟用，getOrLoadWithLock 降級為普通回源載入: Key=[{}]", fullKey);
            return loadAndPopulate(fullKey, ttl, loader);
        }

        // 3. 搶佔單飛互斥鎖並執行 Double-Check，確保僅一個執行緒回源查詢資料庫
        return lockOperator.executeWithLock(CACHE_LOAD_LOCK_PREFIX + key, lockWaitTime, () -> {
            String secondRead = stringBucket(fullKey).get();
            if (secondRead != null) {
                log.debug("[Redis-Cache] Double-Check 命中快取，免除重複回源: Key=[{}]", fullKey);
                return NULL_PLACEHOLDER.equals(secondRead) ? null : deserialize(fullKey, secondRead, type);
            }
            return loadAndPopulate(fullKey, ttl, loader);
        });
    }

    @Override
    public boolean delete(String key) {
        String fullKey = keyPrefixResolver.cacheKey(key);
        return stringBucket(fullKey).delete();
    }

    @Override
    public long delete(Collection<String> keys) {
        if (keys == null || keys.isEmpty()) {
            return 0L;
        }
        List<String> fullKeys = keys.stream()
                .filter(Objects::nonNull)
                .map(keyPrefixResolver::cacheKey)
                .toList();
        if (fullKeys.isEmpty()) {
            return 0L;
        }
        return redissonClient.getKeys().delete(fullKeys.toArray(String[]::new));
    }

    @Override
    public boolean exists(String key) {
        String fullKey = keyPrefixResolver.cacheKey(key);
        return stringBucket(fullKey).isExists();
    }

    @Override
    public boolean expire(String key, Duration ttl) {
        Objects.requireNonNull(ttl, "過期時間 (ttl) 不得為 null");
        String fullKey = keyPrefixResolver.cacheKey(key);
        return stringBucket(fullKey).expire(ttl);
    }

    @Override
    public long increment(String key, long delta, Duration ttlIfAbsent) {
        String fullKey = keyPrefixResolver.cacheKey(key);
        RAtomicLong counter = redissonClient.getAtomicLong(fullKey);
        long value = counter.addAndGet(delta);
        // 首次建立計數器（當前值等於本次增量）時設定過期時間，避免計數器永久殘留
        if (ttlIfAbsent != null && !ttlIfAbsent.isZero() && !ttlIfAbsent.isNegative() && value == delta) {
            counter.expire(ttlIfAbsent);
        }
        return value;
    }

    /**
     * 取得使用純 UTF-8 字串編解碼器 ({@link StringCodec#INSTANCE}) 之 Redisson Bucket
     *
     * @param fullKey 含命名空間前綴之完整 Redis 鍵名
     * @return 純字串 {@link RBucket}
     */
    private RBucket<String> stringBucket(String fullKey) {
        return redissonClient.getBucket(fullKey, StringCodec.INSTANCE);
    }

    /**
     * 執行回源載入並依結果回填快取或空值佔位符
     *
     * @param fullKey 含命名空間前綴之完整鍵名
     * @param ttl     快取過期時間
     * @param loader  回源載入器
     * @param <T>     回傳型別
     * @return 載入結果（可能為 {@code null}）
     */
    private <T> T loadAndPopulate(String fullKey, Duration ttl, Supplier<T> loader) {
        T loaded = loader.get();
        if (loaded == null) {
            if (properties.getCache().isCacheNullValues()) {
                Duration nullTtl = properties.getCache().getNullValueTtl();
                Duration safeNullTtl = (nullTtl != null && !nullTtl.isNegative() && !nullTtl.isZero())
                        ? nullTtl
                        : Duration.ofSeconds(30);
                stringBucket(fullKey).set(NULL_PLACEHOLDER, safeNullTtl);
                log.debug("[Redis-Cache] 回源結果為 null，已寫入防穿透空值佔位: Key=[{}], NullTTL=[{}s]",
                        fullKey, safeNullTtl.toSeconds());
            }
            return null;
        }

        Duration effectiveTtl = applyJitter(resolveTtl(ttl));
        stringBucket(fullKey).set(serialize(fullKey, loaded), effectiveTtl);
        log.debug("[Redis-Cache] 回源載入成功並回填快取: Key=[{}], EffectiveTTL=[{}ms]",
                fullKey, effectiveTtl.toMillis());
        return loaded;
    }

    /**
     * 解析有效 TTL（未傳入時退回 {@code blcpgt.redis.cache.default-ttl}）
     *
     * @param ttl 呼叫端指定之過期時間
     * @return 大於 0 之有效過期時間
     */
    private Duration resolveTtl(Duration ttl) {
        Duration target = ttl != null ? ttl : properties.getCache().getDefaultTtl();
        if (target == null || target.isZero() || target.isNegative()) {
            throw new IllegalArgumentException("快取過期時間 (ttl) 必須大於 0");
        }
        return target;
    }

    /**
     * 對 TTL 施加隨機正向抖動（0% ~ +jitterPercent%），打散同時過期時間點以防快取雪崩
     *
     * @param baseTtl 原始過期時間
     * @return 加上隨機抖動後之最終過期時間
     */
    private Duration applyJitter(Duration baseTtl) {
        int jitterPercent = Math.min(Math.max(properties.getCache().getTtlJitterPercent(), 0), 50);
        if (jitterPercent == 0) {
            return baseTtl;
        }
        long baseMillis = baseTtl.toMillis();
        long maxExtraMillis = (baseMillis * jitterPercent) / 100L;
        if (maxExtraMillis <= 0) {
            return baseTtl;
        }
        long extraMillis = ThreadLocalRandom.current().nextLong(maxExtraMillis + 1);
        return Duration.ofMillis(baseMillis + extraMillis);
    }

    /**
     * 透過 Jackson 3 將快取值序列化為純 JSON 字串
     *
     * @param fullKey 完整鍵名（供錯誤日誌定位）
     * @param value   待序列化物件
     * @return JSON 字串
     */
    private String serialize(String fullKey, Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException ex) {
            log.error("[Redis-Cache] 快取物件 JSON 序列化失敗: Key=[{}], 原因: {}", fullKey, ex.getMessage(), ex);
            throw new IllegalStateException("Redis 快取 JSON 序列化失敗 (key=" + fullKey + ")", ex);
        }
    }

    /**
     * 透過 Jackson 3 將 JSON 字串反序列化為目標型別
     *
     * @param fullKey 完整鍵名
     * @param rawJson 原始 JSON 字串
     * @param type    目標型別
     * @param <T>     回傳型別
     * @return 反序列化後實例
     */
    private <T> T deserialize(String fullKey, String rawJson, Class<T> type) {
        try {
            return objectMapper.readValue(rawJson, type);
        } catch (JacksonException ex) {
            log.error("[Redis-Cache] 快取 JSON 反序列化失敗: Key=[{}], TargetType=[{}], 原因: {}",
                    fullKey, type.getSimpleName(), ex.getMessage(), ex);
            throw new IllegalStateException("Redis 快取 JSON 反序列化失敗 (key=" + fullKey + ")", ex);
        }
    }

    /**
     * 透過 Jackson 3 將 JSON 字串反序列化為複雜泛型型別
     *
     * @param fullKey 完整鍵名
     * @param rawJson 原始 JSON 字串
     * @param typeRef Jackson 3 泛型參考
     * @param <T>     回傳型別
     * @return 反序列化後實例
     */
    private <T> T deserialize(String fullKey, String rawJson, TypeReference<T> typeRef) {
        try {
            return objectMapper.readValue(rawJson, typeRef);
        } catch (JacksonException ex) {
            log.error("[Redis-Cache] 快取泛型 JSON 反序列化失敗: Key=[{}], 原因: {}", fullKey, ex.getMessage(), ex);
            throw new IllegalStateException("Redis 快取泛型 JSON 反序列化失敗 (key=" + fullKey + ")", ex);
        }
    }
}
