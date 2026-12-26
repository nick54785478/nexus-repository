package com.blcpgt.sdk.redis.infra.adapter;

import com.blcpgt.sdk.redis.application.exception.LockAcquisitionException;
import com.blcpgt.sdk.redis.application.port.DistributedLockOperator;
import com.blcpgt.sdk.redis.config.RedisSdkProperties;
import com.blcpgt.sdk.redis.infra.support.RedisKeyPrefixResolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * {@link DistributedLockOperator} 之 Redisson 4.x 實作類別 (SDK Outbound Adapter)
 * <p>
 * <b>【架構定位】</b><br>
 * 封裝 {@link RedissonClient} 的 {@link RLock}（支援可重入非公平鎖與公平鎖），
 * 提供「Watchdog 自動續期 ({@code leaseTime = -1})」與「固定租約到期釋放」雙模式，
 * 並於 {@code finally} 嚴格檢核 {@link RLock#isHeldByCurrentThread()} 後解鎖，杜絕誤刪他人鎖或執行緒狀態異常。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
@Slf4j
@RequiredArgsConstructor
public class RedissonDistributedLockOperatorImpl implements DistributedLockOperator {

    /**
     * Redisson 約定常數：傳入 -1 代表啟用 Watchdog 背景自動續期
     */
    private static final long WATCHDOG_LEASE_TIME = -1L;

    /**
     * Redisson 4.x 用戶端實例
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
     * 以 Watchdog 自動續期模式執行受鎖保護之業務邏輯
     *
     * @param lockKey  業務邏輯鎖鍵名，不可為空
     * @param waitTime 最長等待搶鎖時間（為 {@code null} 時採用預設配置）
     * @param action   取得鎖後執行之業務動作，不可為 {@code null}
     * @param <T>      業務回傳值型別
     * @return 業務邏輯回傳結果
     */
    @Override
    public <T> T executeWithLock(String lockKey, Duration waitTime, Supplier<T> action) {
        return doExecute(lockKey, waitTime, WATCHDOG_LEASE_TIME, false, action);
    }

    /**
     * 以顯式固定租約時間執行受鎖保護之業務邏輯（不啟用 Watchdog）
     *
     * @param lockKey   業務邏輯鎖鍵名，不可為空
     * @param waitTime  最長等待搶鎖時間（為 {@code null} 時採用預設配置）
     * @param leaseTime 固定持有鎖時間，必須大於 0
     * @param action    取得鎖後執行之業務動作，不可為 {@code null}
     * @param <T>       業務回傳值型別
     * @return 業務邏輯回傳結果
     */
    @Override
    public <T> T executeWithLock(String lockKey, Duration waitTime, Duration leaseTime, Supplier<T> action) {
        Objects.requireNonNull(leaseTime, "固定租約時間 (leaseTime) 不得為 null");
        if (leaseTime.isZero() || leaseTime.isNegative()) {
            throw new IllegalArgumentException("固定租約時間 (leaseTime) 必須大於 0");
        }
        return doExecute(lockKey, waitTime, leaseTime.toMillis(), false, action);
    }

    /**
     * 以公平鎖（先到先得）搭配 Watchdog 自動續期模式執行受鎖保護之業務邏輯
     *
     * @param lockKey  業務邏輯鎖鍵名，不可為空
     * @param waitTime 最長等待搶鎖時間
     * @param action   取得鎖後執行之業務動作，不可為 {@code null}
     * @param <T>      業務回傳值型別
     * @return 業務邏輯回傳結果
     */
    @Override
    public <T> T executeWithFairLock(String lockKey, Duration waitTime, Supplier<T> action) {
        return doExecute(lockKey, waitTime, WATCHDOG_LEASE_TIME, true, action);
    }

    /**
     * 核心加鎖、執行與安全解鎖骨架方法
     *
     * @param lockKey         業務邏輯鎖鍵名
     * @param waitTime        最長等待搶鎖時間（可為 {@code null}）
     * @param leaseTimeMillis 鎖租約毫秒數（{@code -1L} 表示啟用 Redisson Watchdog 自動續期）
     * @param fair            是否使用公平鎖
     * @param action          臨界區業務動作
     * @param <T>             回傳型別
     * @return 業務回傳值
     */
    private <T> T doExecute(
            String lockKey,
            Duration waitTime,
            long leaseTimeMillis,
            boolean fair,
            Supplier<T> action) {
        // 1. 檢核必要參數並解析完整命名空間鎖鍵
        Objects.requireNonNull(action, "受鎖保護之業務動作 (action) 不得為 null");
        String fullKey = keyPrefixResolver.lockKey(lockKey);
        long waitMillis = resolveWaitMillis(waitTime);

        // 2. 依設定取得一般可重入鎖或公平鎖實例
        RLock lock = fair ? redissonClient.getFairLock(fullKey) : redissonClient.getLock(fullKey);
        boolean acquired = false;

        try {
            // 3. 嘗試透過 Redisson Pub/Sub 機制搶佔鎖；leaseTimeMillis == -1 時自動啟動 Watchdog 續期
            acquired = lock.tryLock(waitMillis, leaseTimeMillis, TimeUnit.MILLISECONDS);
            if (!acquired) {
                log.warn("[Redis-Lock] 搶佔分散式鎖逾時失敗: Key=[{}], Wait=[{}ms], Fair=[{}]",
                        fullKey, waitMillis, fair);
                throw new LockAcquisitionException(lockKey,
                        String.format("無法於 %d ms 內取得分散式鎖: %s", waitMillis, lockKey));
            }

            log.debug("[Redis-Lock] 成功取得分散式鎖: Key=[{}], Lease=[{}ms], Fair=[{}]",
                    fullKey, leaseTimeMillis, fair);
            return action.get();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.warn("[Redis-Lock] 等待分散式鎖期間執行緒遭中斷: Key=[{}]", fullKey, ex);
            throw new LockAcquisitionException(lockKey, "等待分散式鎖期間執行緒被中斷: " + lockKey, ex);
        } finally {
            // 4. 安全解鎖：僅當本執行緒成功加鎖且當前仍持有該鎖時才執行 unlock，避免誤刪他人鎖
            if (acquired) {
                unlockSafely(lock, fullKey);
            }
        }
    }

    /**
     * 解析搶鎖等待毫秒數（未指定時退回 {@code blcpgt.redis.lock.default-wait-time}）
     *
     * @param waitTime 呼叫端傳入之等待時間
     * @return 非負等待毫秒數
     */
    private long resolveWaitMillis(Duration waitTime) {
        Duration effective = waitTime != null ? waitTime : properties.getLock().getDefaultWaitTime();
        if (effective == null || effective.isNegative()) {
            return 0L;
        }
        return effective.toMillis();
    }

    /**
     * 安全釋放分散式鎖：先確認鎖仍存在且由當前執行緒持有，再執行解鎖
     *
     * @param lock    Redisson 鎖實例
     * @param fullKey 完整鎖鍵名（供日誌定位）
     */
    private void unlockSafely(RLock lock, String fullKey) {
        if (lock.isLocked() && lock.isHeldByCurrentThread()) {
            lock.unlock();
            log.debug("[Redis-Lock] 已安全釋放分散式鎖: Key=[{}]", fullKey);
        } else {
            log.warn("[Redis-Lock] 鎖已提前過期或非由當前執行緒持有，略過 unlock: Key=[{}]", fullKey);
        }
    }
}
