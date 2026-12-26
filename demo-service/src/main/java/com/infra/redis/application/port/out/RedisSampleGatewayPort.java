package com.infra.redis.application.port.out;

import com.infra.redis.application.contract.HotItemGottenResult;
import com.infra.redis.application.contract.RedisSdkStatusGottenResult;

import java.time.Duration;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Redis Sample 出站基礎設施閘道埠 (Outbound Port — 遵循 AGENTS.md 3-8)
 * <p>
 * <b>【六角形架構隔離】</b><br>
 * 應用層透過本介面操作分散式鎖、限流、快取與冪等能力，完全不直接依賴 Redisson、
 * {@code StringRedisTemplate} 或 {@code blcpgt-infra-starter-redis} 實作類別，
 * 所有 SDK 介接細節均封裝於基礎設施層 {@code RedisSampleGatewayAdapter}。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public interface RedisSampleGatewayPort {

    /**
     * 以 Watchdog 自動續期模式執行受分散式鎖保護之邏輯
     *
     * @param lockKey  邏輯鎖鍵名
     * @param waitTime 最長等待時間
     * @param action   臨界區動作
     * @param <T>      回傳型別
     * @return 動作回傳值
     */
    <T> T executeWithWatchdogLock(String lockKey, Duration waitTime, Supplier<T> action);

    /**
     * 以顯式固定租約模式執行受分散式鎖保護之邏輯（關閉 Watchdog）
     *
     * @param lockKey   邏輯鎖鍵名
     * @param waitTime  最長等待時間
     * @param leaseTime 固定租約時長
     * @param action    臨界區動作
     * @param <T>       回傳型別
     * @return 動作回傳值
     */
    <T> T executeWithFixedLeaseLock(String lockKey, Duration waitTime, Duration leaseTime, Supplier<T> action);

    /**
     * 以公平鎖（先到先得 + Watchdog 續期）執行受鎖保護之邏輯
     *
     * @param lockKey  邏輯鎖鍵名
     * @param waitTime 最長等待時間
     * @param action   臨界區動作
     * @param <T>      回傳型別
     * @return 動作回傳值
     */
    <T> T executeWithFairLock(String lockKey, Duration waitTime, Supplier<T> action);

    /**
     * 設定指定商品庫存至快取
     *
     * @param stockKey 庫存鍵名
     * @param stock    庫存數量
     * @param ttl      存活時間
     */
    void saveStock(String stockKey, int stock, Duration ttl);

    /**
     * 讀取指定商品庫存
     *
     * @param stockKey 庫存鍵名
     * @return 當前庫存（未找到時回傳空）
     */
    Optional<Integer> getStock(String stockKey);

    /**
     * 嘗試在令牌桶視窗內取得 1 枚限流令牌
     *
     * @param resourceKey 限流鍵名
     * @param maxPermits  最大令牌數
     * @param window      時間視窗
     * @return {@code true} 表示放行；{@code false} 表示超限遭拒
     */
    boolean tryAcquireRateLimit(String resourceKey, long maxPermits, Duration window);

    /**
     * 以限流模板執行作業（超限自動拋出業務 429 異常）
     *
     * @param resourceKey 限流鍵名
     * @param maxPermits  最大令牌數
     * @param window      時間視窗
     * @param action      放行後執行之動作
     * @param <T>         回傳型別
     * @return 執行結果
     */
    <T> T executeWithRateLimit(String resourceKey, long maxPermits, Duration window, Supplier<T> action);

    /**
     * 嘗試搶佔冪等防重鍵
     *
     * @param idempotencyKey 冪等鍵名
     * @param ttl            保留時長
     * @return {@code true} 表示首次進入成功搶佔；{@code false} 表示重複請求
     */
    boolean tryAcquireIdempotency(String idempotencyKey, Duration ttl);

    /**
     * 主動釋放冪等鍵（用於業務失敗需允許重試時）
     *
     * @param idempotencyKey 冪等鍵名
     */
    void releaseIdempotency(String idempotencyKey);

    /**
     * 透過單飛互斥防擊穿模式讀取或回源載入熱點商品
     *
     * @param cacheKey     熱點商品快取鍵
     * @param cacheTtl     快取存活時間
     * @param lockWaitTime 單飛搶鎖最長等待時間
     * @param loader       回源載入器
     * @return 熱點商品結果
     */
    HotItemGottenResult getOrLoadHotItemWithLock(
            String cacheKey,
            Duration cacheTtl,
            Duration lockWaitTime,
            Supplier<HotItemGottenResult> loader
    );

    /**
     * 取得當前裝配之 Redis SDK 配置屬性與實際 Adapter 狀態摘要
     *
     * @return Redis SDK 狀態 DTO
     */
    RedisSdkStatusGottenResult getSdkStatus();
}
