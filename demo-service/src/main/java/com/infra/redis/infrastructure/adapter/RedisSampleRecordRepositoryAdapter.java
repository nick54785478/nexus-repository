package com.infra.redis.infrastructure.adapter;

import com.blcpgt.sdk.id.application.port.IdGenerator;
import com.infra.redis.application.contract.FlashSaleOrderGottenResult;
import com.infra.redis.application.contract.FlashSaleRecordGottenResult;
import com.infra.redis.application.contract.FlashSaleSimulatedResult;
import com.infra.redis.application.contract.RateLimitRecordGottenResult;
import com.infra.redis.application.port.out.RedisSampleRecordRepositoryPort;
import com.infra.redis.infrastructure.persistence.flashsale.entity.FlashSaleOrderJpaEntity;
import com.infra.redis.infrastructure.persistence.flashsale.entity.FlashSaleRecordJpaEntity;
import com.infra.redis.infrastructure.persistence.flashsale.repository.FlashSaleOrderJpaRepository;
import com.infra.redis.infrastructure.persistence.flashsale.repository.FlashSaleRecordJpaRepository;
import com.infra.redis.infrastructure.persistence.ratelimit.entity.RateLimitRecordJpaEntity;
import com.infra.redis.infrastructure.persistence.ratelimit.repository.RateLimitRecordJpaRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Redis Sample 測試紀錄持久化出站適配器 (Outbound Adapter — 遵循 AGENTS.md 3-9)
 * <p>
 * <b>【六角形架構防腐】</b><br>
 * 實作 {@link RedisSampleRecordRepositoryPort}，負責在應用層 DTO 與 JPA ORM 實體
 * （{@link RateLimitRecordJpaEntity}、{@link FlashSaleRecordJpaEntity}）之間進行雙向映射，
 * 並搭配 {@link IdGenerator} 生成 64-bit 雪花主鍵 ID。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Component
public class RedisSampleRecordRepositoryAdapter implements RedisSampleRecordRepositoryPort {

    private final RateLimitRecordJpaRepository rateLimitRecordJpaRepository;
    private final FlashSaleRecordJpaRepository flashSaleRecordJpaRepository;
    private final FlashSaleOrderJpaRepository flashSaleOrderJpaRepository;
    private final IdGenerator idGenerator;

    /**
     * 建構 Redis Sample 測試紀錄持久化適配器
     *
     * @param rateLimitRecordJpaRepository 限流紀錄 JPA Repository
     * @param flashSaleRecordJpaRepository 秒殺壓測紀錄 JPA Repository
     * @param flashSaleOrderJpaRepository  搶購成功訂單 JPA Repository
     * @param idGenerator                  分散式雪花發號器
     */
    public RedisSampleRecordRepositoryAdapter(
            RateLimitRecordJpaRepository rateLimitRecordJpaRepository,
            FlashSaleRecordJpaRepository flashSaleRecordJpaRepository,
            FlashSaleOrderJpaRepository flashSaleOrderJpaRepository,
            IdGenerator idGenerator) {
        this.rateLimitRecordJpaRepository = rateLimitRecordJpaRepository;
        this.flashSaleRecordJpaRepository = flashSaleRecordJpaRepository;
        this.flashSaleOrderJpaRepository = flashSaleOrderJpaRepository;
        this.idGenerator = idGenerator;
    }

    /**
     * 持久化單筆限流放行或攔截明細
     *
     * @param resourceKey   受保護資源鍵名
     * @param attemptNo     當次測試序號
     * @param maxPermits    視窗內最大允許次數
     * @param windowSeconds 統計視窗秒數
     * @param allowed       是否獲准放行
     * @param traceId       全鏈路追蹤碼
     * @param remark        備註說明
     */
    @Override
    public void saveRateLimitRecord(
            String resourceKey,
            int attemptNo,
            long maxPermits,
            long windowSeconds,
            boolean allowed,
            String traceId,
            String remark) {
        RateLimitRecordJpaEntity entity = new RateLimitRecordJpaEntity(
                idGenerator.nextId(),
                resourceKey,
                attemptNo,
                maxPermits,
                windowSeconds,
                allowed,
                traceId,
                remark,
                Instant.now()
        );
        rateLimitRecordJpaRepository.save(entity);
    }

    /**
     * 查詢最近 50 筆限流測試紀錄（支援按資源鍵篩選）
     *
     * @param resourceKey 可選之資源鍵名
     * @return 限流測試紀錄 DTO 清單
     */
    @Override
    public List<RateLimitRecordGottenResult> findRecentRateLimitRecords(String resourceKey) {
        List<RateLimitRecordJpaEntity> entities = (resourceKey != null && !resourceKey.isBlank())
                ? rateLimitRecordJpaRepository.findTop50ByResourceKeyOrderByRecordedAtDesc(resourceKey.trim())
                : rateLimitRecordJpaRepository.findTop50ByOrderByRecordedAtDesc();
        return entities.stream().map(this::toRateLimitResult).toList();
    }

    /**
     * 批次清空限流測試紀錄表
     */
    @Override
    public void clearRateLimitRecords() {
        rateLimitRecordJpaRepository.deleteAllInBatch();
    }

    /**
     * 持久化單次高併發秒殺壓測紀錄
     *
     * @param result  秒殺壓測結果 DTO
     * @param traceId 全鏈路追蹤碼
     */
    @Override
    public void saveFlashSaleRecord(FlashSaleSimulatedResult result, String traceId) {
        FlashSaleRecordJpaEntity entity = new FlashSaleRecordJpaEntity(
                idGenerator.nextId(),
                result.skuId(),
                result.initialStock(),
                result.concurrentRequests(),
                result.useLock(),
                result.lockMode(),
                result.successCount(),
                result.outOfStockCount(),
                result.lockTimeoutCount(),
                result.finalStock(),
                result.persistedOrderCount(),
                result.oversold(),
                result.elapsedMillis(),
                traceId,
                result.summary(),
                Instant.now()
        );
        flashSaleRecordJpaRepository.save(entity);
    }

    /**
     * 查詢最近 20 筆高併發秒殺壓測紀錄
     *
     * @return 秒殺壓測紀錄 DTO 清單
     */
    @Override
    public List<FlashSaleRecordGottenResult> findRecentFlashSaleRecords() {
        return flashSaleRecordJpaRepository.findTop20ByOrderByRecordedAtDesc()
                .stream()
                .map(this::toFlashSaleResult)
                .toList();
    }

    /**
     * 清除指定商品既有搶購訂單（於獨立事務中執行刪除）
     *
     * @param skuId 商品編號
     */
    @Override
    @Transactional
    public void clearFlashSaleOrdersBySku(String skuId) {
        flashSaleOrderJpaRepository.deleteBySkuId(skuId);
    }

    /**
     * 將單筆搶購成功訂單寫入 JPA 表 ({@code redis_flash_sale_order})
     *
     * @param skuId            商品編號
     * @param buyerId          買家識別碼
     * @param lockMode         鎖模式
     * @param stockAfterDeduct 扣減後剩餘庫存
     * @param traceId          全鏈路追蹤碼
     */
    @Override
    public void saveFlashSaleOrder(
            String skuId,
            String buyerId,
            String lockMode,
            int stockAfterDeduct,
            String traceId) {
        FlashSaleOrderJpaEntity entity = new FlashSaleOrderJpaEntity(
                idGenerator.nextId(),
                skuId,
                buyerId,
                lockMode,
                stockAfterDeduct,
                traceId,
                Instant.now()
        );
        flashSaleOrderJpaRepository.save(entity);
    }

    /**
     * 統計指定商品於資料庫實際落庫之訂單總筆數
     *
     * @param skuId 商品編號
     * @return 訂單總筆數
     */
    @Override
    public long countFlashSaleOrdersBySku(String skuId) {
        return flashSaleOrderJpaRepository.countBySkuId(skuId);
    }

    /**
     * 查詢搶購成功訂單明細（依商品編號升序或全表降序）
     *
     * @param skuId 商品編號（可選）
     * @return 搶購訂單 DTO 清單
     */
    @Override
    public List<FlashSaleOrderGottenResult> findFlashSaleOrders(String skuId) {
        List<FlashSaleOrderJpaEntity> entities = (skuId != null && !skuId.isBlank())
                ? flashSaleOrderJpaRepository.findTop100BySkuIdOrderByCreatedOrderAtAsc(skuId.trim())
                : flashSaleOrderJpaRepository.findTop100ByOrderByCreatedOrderAtDesc();
        return entities.stream().map(this::toFlashSaleOrderResult).toList();
    }

    /**
     * 將限流紀錄 JPA 實體轉換為應用層 DTO
     *
     * @param entity 限流紀錄 JPA 實體
     * @return 限流紀錄 DTO
     */
    private RateLimitRecordGottenResult toRateLimitResult(RateLimitRecordJpaEntity entity) {
        return new RateLimitRecordGottenResult(
                entity.getId(),
                entity.getResourceKey(),
                entity.getAttemptNo(),
                entity.getMaxPermits(),
                entity.getWindowSeconds(),
                Boolean.TRUE.equals(entity.getAllowed()),
                entity.getStatus(),
                entity.getTraceId(),
                entity.getRemark(),
                entity.getRecordedAt()
        );
    }

    /**
     * 將秒殺壓測 JPA 實體轉換為應用層 DTO
     *
     * @param entity 秒殺壓測 JPA 實體
     * @return 秒殺壓測紀錄 DTO
     */
    private FlashSaleRecordGottenResult toFlashSaleResult(FlashSaleRecordJpaEntity entity) {
        return new FlashSaleRecordGottenResult(
                entity.getId(),
                entity.getSkuId(),
                entity.getInitialStock(),
                entity.getConcurrentRequests(),
                Boolean.TRUE.equals(entity.getUseLock()),
                entity.getLockMode(),
                entity.getSuccessCount(),
                entity.getOutOfStockCount(),
                entity.getLockTimeoutCount(),
                entity.getFinalStock(),
                entity.getPersistedOrderCount() != null ? entity.getPersistedOrderCount() : 0L,
                Boolean.TRUE.equals(entity.getOversold()),
                entity.getElapsedMillis(),
                entity.getTraceId(),
                entity.getSummary(),
                entity.getRecordedAt()
        );
    }

    /**
     * 將搶購訂單 JPA 實體轉換為應用層 DTO
     *
     * @param entity 搶購訂單 JPA 實體
     * @return 搶購訂單 DTO
     */
    private FlashSaleOrderGottenResult toFlashSaleOrderResult(FlashSaleOrderJpaEntity entity) {
        return new FlashSaleOrderGottenResult(
                entity.getId(),
                entity.getSkuId(),
                entity.getBuyerId(),
                entity.getLockMode(),
                entity.getStockAfterDeduct(),
                entity.getTraceId(),
                entity.getCreatedOrderAt()
        );
    }
}
