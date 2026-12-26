package com.blcpgt.sdk.redis.application.exception;

import com.blcpgt.sdk.core.exception.BaseException;
import com.blcpgt.sdk.core.exception.CommonErrorCode;

/**
 * 分散式鎖搶佔失敗異常 (Lock Acquisition Exception)
 * <p>
 * <b>【架構定位】</b><br>
 * 繼承純 Java 核心契約 {@link BaseException}，當透過 {@code DistributedLockOperator} 於指定等待時間內無法取得鎖，
 * 或等待執行緒被中斷時拋出；下游若引入 {@code blcpgt-infra-starter-web} 可自動由全域異常處理器包裝為標準 {@code ApiResponse}。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
public class LockAcquisitionException extends BaseException {

    private final String lockKey;

    /**
     * 建立搶鎖失敗異常
     *
     * @param lockKey 搶佔失敗之邏輯鎖鍵名
     * @param message 異常說明訊息
     */
    public LockAcquisitionException(String lockKey, String message) {
        super(CommonErrorCode.TOO_MANY_REQUESTS.getCode(), message);
        this.lockKey = lockKey;
    }

    /**
     * 建立含底層原因之搶鎖失敗異常
     *
     * @param lockKey 搶佔失敗之邏輯鎖鍵名
     * @param message 異常說明訊息
     * @param cause   原始底層例外（如 {@link InterruptedException}）
     */
    public LockAcquisitionException(String lockKey, String message, Throwable cause) {
        super(CommonErrorCode.TOO_MANY_REQUESTS.getCode(), message);
        initCause(cause);
        this.lockKey = lockKey;
    }

    /**
     * 取得搶佔失敗之邏輯鎖鍵名
     *
     * @return 鎖鍵名
     */
    public String getLockKey() {
        return lockKey;
    }
}
