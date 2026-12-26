package com.blcpgt.sdk.redis.application.port;

import com.blcpgt.sdk.redis.application.exception.LockAcquisitionException;

import java.time.Duration;
import java.util.function.Supplier;

/**
 * 分散式互斥鎖操作介面 (Public SDK Port — 基於 Redisson 4.x，遵循 N + Ver 命名規範)
 * <p>
 * <b>【架構定位與 Watchdog 雙模式設計】</b><br>
 * 提供「Watchdog 自動續期（不傳 {@code leaseTime}）」與「顯式固定租約（傳入 {@code leaseTime}）」雙重載，
 * 讓下游微服務依業務場景彈性選擇，並由 SDK 統一保障 {@code try-finally} + {@code isHeldByCurrentThread()} 安全解鎖，
 * 杜絕誤刪他人鎖與忘記釋放等常見風險。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
public interface DistributedLockOperator {

    /**
     * 以 Redisson Watchdog 自動續期模式執行受鎖保護的業務邏輯（預設推薦）
     * <p>
     * 業務尚未結束前 Redisson 會自動背景續期，避免長耗時操作因鎖提前過期導致併發重入；
     * 若服務進程異常宕機則於 Watchdog 超時後自動釋放不死鎖。
     * </p>
     *
     * @param lockKey  業務邏輯鎖鍵名（SDK 會自動補上命名空間前綴 {@code <prefix>:lock:}）
     * @param waitTime 最長等待搶鎖時間（傳入 {@code null} 時採用 {@code blcpgt.redis.lock.default-wait-time}）
     * @param action   取得鎖後欲執行之業務邏輯
     * @param <T>      業務回傳值型別
     * @return 業務邏輯回傳結果
     * @throws LockAcquisitionException 超過等待時間仍無法取得鎖，或等待執行緒遭中斷時拋出
     */
    <T> T executeWithLock(String lockKey, Duration waitTime, Supplier<T> action);

    /**
     * 以顯式固定租約時間執行受鎖保護的業務邏輯（關閉 Watchdog，到期強制自動釋放）
     * <p>
     * 適用於外部呼叫可能長時間卡死或定時任務防重等需要硬上限超時退場的場景。
     * </p>
     *
     * @param lockKey   業務邏輯鎖鍵名
     * @param waitTime  最長等待搶鎖時間
     * @param leaseTime 固定鎖持有時間（到期自動釋放，不啟用 Watchdog）
     * @param action    取得鎖後欲執行之業務邏輯
     * @param <T>       業務回傳值型別
     * @return 業務邏輯回傳結果
     * @throws LockAcquisitionException 超過等待時間仍無法取得鎖，或等待執行緒遭中斷時拋出
     */
    <T> T executeWithLock(String lockKey, Duration waitTime, Duration leaseTime, Supplier<T> action);

    /**
     * 無回傳值重載：以 Watchdog 自動續期模式執行受鎖保護之作業
     *
     * @param lockKey  業務邏輯鎖鍵名
     * @param waitTime 最長等待搶鎖時間
     * @param action   取得鎖後欲執行之無回傳業務邏輯
     */
    default void executeWithLock(String lockKey, Duration waitTime, Runnable action) {
        executeWithLock(lockKey, waitTime, () -> {
            action.run();
            return null;
        });
    }

    /**
     * 無回傳值重載：以顯式固定租約模式執行受鎖保護之作業
     *
     * @param lockKey   業務邏輯鎖鍵名
     * @param waitTime  最長等待搶鎖時間
     * @param leaseTime 固定鎖持有時間
     * @param action    取得鎖後欲執行之無回傳業務邏輯
     */
    default void executeWithLock(String lockKey, Duration waitTime, Duration leaseTime, Runnable action) {
        executeWithLock(lockKey, waitTime, leaseTime, () -> {
            action.run();
            return null;
        });
    }

    /**
     * 公平鎖模式（嚴格依先到先得順序取得鎖，Watchdog 自動續期）
     *
     * @param lockKey  業務邏輯鎖鍵名
     * @param waitTime 最長等待搶鎖時間
     * @param action   取得鎖後欲執行之業務邏輯
     * @param <T>      業務回傳值型別
     * @return 業務邏輯回傳結果
     * @throws LockAcquisitionException 超過等待時間仍無法取得鎖，或等待執行緒遭中斷時拋出
     */
    <T> T executeWithFairLock(String lockKey, Duration waitTime, Supplier<T> action);
}
