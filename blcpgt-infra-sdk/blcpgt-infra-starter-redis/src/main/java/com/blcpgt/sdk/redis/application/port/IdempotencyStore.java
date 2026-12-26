package com.blcpgt.sdk.redis.application.port;

import java.time.Duration;

/**
 * 冪等去重儲存介面 (Public SDK Port)
 * <p>
 * <b>【架構定位與零耦合設計】</b><br>
 * 基於 Redis 原子 {@code SET NX EX} 提供跨節點冪等防重能力；
 * 適用於 HTTP 防重複提交（{@code Idempotency-Key}）以及由下游微服務自行注入至
 * Kafka {@code BaseEventHandler} 或 RabbitMQ {@code BaseEventListener} 實作消費去重，
 * {@code starter-redis} 與 MQ 切片之間保持 100% 零依賴。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
public interface IdempotencyStore {

    /**
     * 原子搶佔冪等鍵（{@code SET NX EX}）
     *
     * @param idempotencyKey 冪等識別鍵（如 {@code eventId}、{@code taskId} 或請求冪等碼）
     * @param ttl            冪等鍵保留時間（為 {@code null} 時採用預設 {@code blcpgt.redis.idempotency.default-ttl}）
     * @return {@code true} 表示首次進入且成功佔位；{@code false} 表示重複請求應直接略過
     */
    boolean tryAcquire(String idempotencyKey, Duration ttl);

    /**
     * 以預設保留時間原子搶佔冪等鍵
     *
     * @param idempotencyKey 冪等識別鍵
     * @return {@code true} 表示首次進入；{@code false} 表示重複請求
     */
    default boolean tryAcquire(String idempotencyKey) {
        return tryAcquire(idempotencyKey, null);
    }

    /**
     * 查詢冪等鍵是否已存在
     *
     * @param idempotencyKey 冪等識別鍵
     * @return {@code true} 表示已存在（已處理或處理中）
     */
    boolean exists(String idempotencyKey);

    /**
     * 主動釋放冪等鍵（用於業務邏輯拋錯且希望允許上游或 MQ 重試機制重新進入的場景）
     *
     * @param idempotencyKey 冪等識別鍵
     */
    void release(String idempotencyKey);
}
