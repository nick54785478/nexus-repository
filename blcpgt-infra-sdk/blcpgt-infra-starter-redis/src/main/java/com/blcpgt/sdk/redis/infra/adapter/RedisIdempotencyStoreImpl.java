package com.blcpgt.sdk.redis.infra.adapter;

import com.blcpgt.sdk.redis.application.port.IdempotencyStore;
import com.blcpgt.sdk.redis.config.RedisSdkProperties;
import com.blcpgt.sdk.redis.infra.support.RedisKeyPrefixResolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;

import java.time.Duration;

/**
 * {@link IdempotencyStore} 之 Redis 實作類別 (SDK Outbound Adapter — Redisson 原生原子 {@code SET NX PX})
 * <p>
 * <b>【架構定位】</b><br>
 * 直接透過 {@link RedissonClient} 搭配 {@link StringCodec#INSTANCE} 執行 {@link RBucket#setIfAbsent(Object, Duration)}
 * 原子搶佔指令，儲存純 UTF-8 輕量標記 {@code "1"}，實現零競爭條件的跨節點冪等防重，
 * 同時完全避開 {@code redisson-spring-data} 與 Spring Data Redis 4.2 橋接簽章不相容風險。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
@Slf4j
@RequiredArgsConstructor
public class RedisIdempotencyStoreImpl implements IdempotencyStore {

    /**
     * 冪等佔位鍵固定儲存值（輕量 1 byte 純 UTF-8 字串標記）
     */
    private static final String MARKER_VALUE = "1";

    /**
     * Redisson 用戶端（直接執行純字串 Redis 指令）
     */
    private final RedissonClient redissonClient;

    /**
     * 全域 Key 命名空間前綴解析器
     */
    private final RedisKeyPrefixResolver keyPrefixResolver;

    /**
     * Redis SDK 外部化配置屬性
     */
    private final RedisSdkProperties properties;

    /**
     * 原子搶佔冪等鍵（首次回傳 {@code true}；重複回傳 {@code false}）
     *
     * @param idempotencyKey 冪等識別鍵，不可為空
     * @param ttl            保留時間（為 {@code null} 時採用 {@code blcpgt.redis.idempotency.default-ttl}）
     * @return 是否首次成功搶佔
     */
    @Override
    public boolean tryAcquire(String idempotencyKey, Duration ttl) {
        String fullKey = keyPrefixResolver.idempotencyKey(idempotencyKey);
        Duration effectiveTtl = resolveTtl(ttl);

        boolean success = stringBucket(fullKey).setIfAbsent(MARKER_VALUE, effectiveTtl);
        if (success) {
            log.debug("[Redis-Idempotency] 首次搶佔冪等鍵成功: Key=[{}], TTL=[{}]", fullKey, effectiveTtl);
        } else {
            log.info("[Redis-Idempotency] 偵測到重複請求/事件，略過執行: Key=[{}]", fullKey);
        }
        return success;
    }

    /**
     * 查詢冪等鍵是否已存在
     *
     * @param idempotencyKey 冪等識別鍵
     * @return 是否已存在
     */
    @Override
    public boolean exists(String idempotencyKey) {
        String fullKey = keyPrefixResolver.idempotencyKey(idempotencyKey);
        return stringBucket(fullKey).isExists();
    }

    /**
     * 主動釋放冪等鍵（供業務處理拋錯且需允許重試時呼叫）
     *
     * @param idempotencyKey 冪等識別鍵
     */
    @Override
    public void release(String idempotencyKey) {
        String fullKey = keyPrefixResolver.idempotencyKey(idempotencyKey);
        stringBucket(fullKey).delete();
        log.debug("[Redis-Idempotency] 已釋放冪等鍵以允許後續重試: Key=[{}]", fullKey);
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
     * 解析有效冪等鍵保留時間（未指定時退回預設 24 小時）
     *
     * @param ttl 呼叫端指定之保留時間
     * @return 大於 0 之有效保留時間
     */
    private Duration resolveTtl(Duration ttl) {
        Duration target = ttl != null ? ttl : properties.getIdempotency().getDefaultTtl();
        if (target == null || target.isZero() || target.isNegative()) {
            throw new IllegalArgumentException("冪等鍵保留時間 (ttl) 必須大於 0");
        }
        return target;
    }
}
