package com.blcpgt.sdk.redis.infra.adapter;

import com.blcpgt.sdk.redis.application.port.IdempotencyStore;
import com.blcpgt.sdk.redis.config.RedisSdkProperties;
import com.blcpgt.sdk.redis.infra.support.RedisKeyPrefixResolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;

/**
 * {@link IdempotencyStore} 之 Redis 實作類別 (SDK Outbound Adapter — 原子 {@code SET NX EX})
 * <p>
 * <b>【架構定位】</b><br>
 * 基於 {@link StringRedisTemplate#opsForValue()} 的 {@code setIfAbsent(key, "1", ttl)} 原子指令，
 * 實現零競爭條件的跨節點冪等搶佔，並透過 {@link RedisKeyPrefixResolver} 自動套用 {@code <prefix>:idem:} 命名空間隔離。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
@Slf4j
@RequiredArgsConstructor
public class RedisIdempotencyStoreImpl implements IdempotencyStore {

    /**
     * 冪等佔位鍵固定儲存值（輕量 1 byte 標記）
     */
    private static final String MARKER_VALUE = "1";

    /**
     * Spring Data Redis 純字串操作模板
     */
    private final StringRedisTemplate stringRedisTemplate;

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

        Boolean acquired = stringRedisTemplate.opsForValue().setIfAbsent(fullKey, MARKER_VALUE, effectiveTtl);
        boolean success = Boolean.TRUE.equals(acquired);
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
        return Boolean.TRUE.equals(stringRedisTemplate.hasKey(fullKey));
    }

    /**
     * 主動釋放冪等鍵（供業務處理拋錯且需允許重試時呼叫）
     *
     * @param idempotencyKey 冪等識別鍵
     */
    @Override
    public void release(String idempotencyKey) {
        String fullKey = keyPrefixResolver.idempotencyKey(idempotencyKey);
        stringRedisTemplate.delete(fullKey);
        log.debug("[Redis-Idempotency] 已釋放冪等鍵以允許後續重試: Key=[{}]", fullKey);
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
