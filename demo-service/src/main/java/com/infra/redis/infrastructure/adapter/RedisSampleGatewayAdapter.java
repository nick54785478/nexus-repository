package com.infra.redis.infrastructure.adapter;

import com.blcpgt.sdk.redis.application.port.CacheOperator;
import com.blcpgt.sdk.redis.application.port.DistributedLockOperator;
import com.blcpgt.sdk.redis.application.port.IdempotencyStore;
import com.blcpgt.sdk.redis.application.port.RateLimiter;
import com.blcpgt.sdk.redis.config.RedisSdkProperties;
import com.blcpgt.sdk.redis.infra.support.RedisKeyPrefixResolver;
import com.infra.redis.application.contract.HotItemGottenResult;
import com.infra.redis.application.contract.RedisSdkStatusGottenResult;
import com.infra.redis.application.port.out.RedisSampleGatewayPort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Redis Sample 出站基礎設施適配器 (Outbound Adapter — 遵循 AGENTS.md 3-9)
 * <p>
 * <b>【六角形架構定位】</b><br>
 * 實作應用層出站埠 {@link RedisSampleGatewayPort}，集中封裝 {@code blcpgt-infra-starter-redis}
 * 所提供之四大核心 Port（{@link DistributedLockOperator}、{@link RateLimiter}、{@link CacheOperator}、{@link IdempotencyStore}），
 * 讓應用層維持與底層 Redis / Redisson 技術實作完全解耦。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Component
@ConditionalOnProperty(prefix = "blcpgt.redis", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RedisSampleGatewayAdapter implements RedisSampleGatewayPort {

    private final DistributedLockOperator distributedLockOperator;
    private final RateLimiter rateLimiter;
    private final CacheOperator cacheOperator;
    private final IdempotencyStore idempotencyStore;
    private final RedisSdkProperties redisSdkProperties;
    private final RedisKeyPrefixResolver keyPrefixResolver;

    /**
     * 建構 Redis Sample 基礎設施適配器
     *
     * @param distributedLockOperator SDK 分散式鎖操作器（Redisson Watchdog 實作）
     * @param rateLimiter             SDK 分散式令牌桶限流器
     * @param cacheOperator           SDK 純 JSON 快取操作器
     * @param idempotencyStore        SDK 原子冪等去重儲存
     * @param redisSdkProperties      Redis SDK 外部化配置屬性
     * @param keyPrefixResolver       Redis 全域命名空間前綴解析器
     */
    public RedisSampleGatewayAdapter(
            DistributedLockOperator distributedLockOperator,
            RateLimiter rateLimiter,
            CacheOperator cacheOperator,
            IdempotencyStore idempotencyStore,
            RedisSdkProperties redisSdkProperties,
            RedisKeyPrefixResolver keyPrefixResolver) {
        this.distributedLockOperator = distributedLockOperator;
        this.rateLimiter = rateLimiter;
        this.cacheOperator = cacheOperator;
        this.idempotencyStore = idempotencyStore;
        this.redisSdkProperties = redisSdkProperties;
        this.keyPrefixResolver = keyPrefixResolver;
    }

    @Override
    public <T> T executeWithWatchdogLock(String lockKey, Duration waitTime, Supplier<T> action) {
        return distributedLockOperator.executeWithLock(lockKey, waitTime, action);
    }

    @Override
    public <T> T executeWithFixedLeaseLock(String lockKey, Duration waitTime, Duration leaseTime, Supplier<T> action) {
        return distributedLockOperator.executeWithLock(lockKey, waitTime, leaseTime, action);
    }

    @Override
    public <T> T executeWithFairLock(String lockKey, Duration waitTime, Supplier<T> action) {
        return distributedLockOperator.executeWithFairLock(lockKey, waitTime, action);
    }

    @Override
    public void saveStock(String stockKey, int stock, Duration ttl) {
        cacheOperator.set(stockKey, stock, ttl);
    }

    @Override
    public Optional<Integer> getStock(String stockKey) {
        return cacheOperator.get(stockKey, Integer.class);
    }

    @Override
    public boolean tryAcquireRateLimit(String resourceKey, long maxPermits, Duration window) {
        return rateLimiter.tryAcquire(resourceKey, maxPermits, window);
    }

    @Override
    public <T> T executeWithRateLimit(String resourceKey, long maxPermits, Duration window, Supplier<T> action) {
        return rateLimiter.executeWithRateLimit(resourceKey, maxPermits, window, action);
    }

    @Override
    public boolean tryAcquireIdempotency(String idempotencyKey, Duration ttl) {
        return idempotencyStore.tryAcquire(idempotencyKey, ttl);
    }

    @Override
    public void releaseIdempotency(String idempotencyKey) {
        idempotencyStore.release(idempotencyKey);
    }

    @Override
    public HotItemGottenResult getOrLoadHotItemWithLock(
            String cacheKey,
            Duration cacheTtl,
            Duration lockWaitTime,
            Supplier<HotItemGottenResult> loader) {
        return cacheOperator.getOrLoadWithLock(cacheKey, HotItemGottenResult.class, cacheTtl, lockWaitTime, loader);
    }

    /**
     * 彙整當前 Redis SDK 實際生效之配置屬性、正規化命名空間前綴與四大 Port 實作類別
     *
     * @return Redis SDK 狀態 DTO
     */
    @Override
    public RedisSdkStatusGottenResult getSdkStatus() {
        return new RedisSdkStatusGottenResult(
                redisSdkProperties.isEnabled(),
                keyPrefixResolver.getNormalizedPrefix(),
                String.valueOf(redisSdkProperties.getLock().getDefaultWaitTime()),
                String.valueOf(redisSdkProperties.getLock().getWatchdogTimeout()),
                redisSdkProperties.getCache().getTtlJitterPercent(),
                distributedLockOperator.getClass().getName(),
                rateLimiter.getClass().getName(),
                cacheOperator.getClass().getName(),
                idempotencyStore.getClass().getName()
        );
    }
}
