package com.infra.redis.application.port.out;

import com.infra.redis.application.contract.FlashSaleRecordGottenResult;
import com.infra.redis.application.contract.FlashSaleSimulatedResult;
import com.infra.redis.application.contract.RateLimitRecordGottenResult;

import java.util.List;

/**
 * Redis Sample 測試紀錄持久化出站埠 (Outbound Port — 遵循 AGENTS.md 3-8)
 * <p>
 * <b>【六角形架構隔離】</b><br>
 * 介面簽章嚴禁出現任何 JPA 實體或資料庫技術物件；所有 ORM 轉換均隔離於基礎設施層
 * {@code RedisSampleRecordRepositoryAdapter} 中執行。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public interface RedisSampleRecordRepositoryPort {

    /**
     * 儲存單筆限流檢查明細至資料庫
     *
     * @param resourceKey   受保護資源鍵名
     * @param attemptNo     測試序號
     * @param maxPermits    視窗最大允許次數
     * @param windowSeconds 統計視窗秒數
     * @param allowed       是否放行
     * @param traceId       全鏈路追蹤碼
     * @param remark        備註說明
     */
    void saveRateLimitRecord(
            String resourceKey,
            int attemptNo,
            long maxPermits,
            long windowSeconds,
            boolean allowed,
            String traceId,
            String remark
    );

    /**
     * 查詢最近 50 筆限流測試紀錄（可依 {@code resourceKey} 篩選）
     *
     * @param resourceKey 可選之資源鍵名（傳入 {@code null} 或空白則查詢全部）
     * @return 限流測試紀錄 DTO 清單
     */
    List<RateLimitRecordGottenResult> findRecentRateLimitRecords(String resourceKey);

    /**
     * 清空所有限流測試紀錄，方便進行新一輪限流壓測
     */
    void clearRateLimitRecords();

    /**
     * 儲存單次高併發秒殺壓測摘要至資料庫
     *
     * @param result  秒殺壓測結果 DTO
     * @param traceId 全鏈路追蹤碼
     */
    void saveFlashSaleRecord(FlashSaleSimulatedResult result, String traceId);

    /**
     * 查詢最近 20 筆高併發秒殺壓測紀錄
     *
     * @return 秒殺壓測紀錄 DTO 清單
     */
    List<FlashSaleRecordGottenResult> findRecentFlashSaleRecords();
}
