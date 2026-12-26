package com.infra.redis.presentation.assembler;

import com.infra.redis.application.contract.CheckRateLimitCommand;
import com.infra.redis.application.contract.DistributedLockExecutedResult;
import com.infra.redis.application.contract.ExecuteDistributedLockCommand;
import com.infra.redis.application.contract.FlashSaleOrderGottenResult;
import com.infra.redis.application.contract.FlashSaleRecordGottenResult;
import com.infra.redis.application.contract.FlashSaleSimulatedResult;
import com.infra.redis.application.contract.GetHotItemQuery;
import com.infra.redis.application.contract.HotItemGottenResult;
import com.infra.redis.application.contract.IdempotentOrderSubmittedResult;
import com.infra.redis.application.contract.ListFlashSaleOrdersQuery;
import com.infra.redis.application.contract.ListRateLimitRecordsQuery;
import com.infra.redis.application.contract.RateLimitCheckedResult;
import com.infra.redis.application.contract.RateLimitRecordGottenResult;
import com.infra.redis.application.contract.RedisSdkStatusGottenResult;
import com.infra.redis.application.contract.SimulateFlashSaleCommand;
import com.infra.redis.application.contract.SubmitIdempotentOrderCommand;
import com.infra.redis.presentation.resource.in.CheckRateLimitResource;
import com.infra.redis.presentation.resource.in.ExecuteDistributedLockResource;
import com.infra.redis.presentation.resource.in.SimulateFlashSaleResource;
import com.infra.redis.presentation.resource.in.SubmitIdempotentOrderResource;
import com.infra.redis.presentation.resource.out.DistributedLockExecutedResource;
import com.infra.redis.presentation.resource.out.FlashSaleOrderRetrievedResource;
import com.infra.redis.presentation.resource.out.FlashSaleRecordRetrievedResource;
import com.infra.redis.presentation.resource.out.FlashSaleSimulatedResource;
import com.infra.redis.presentation.resource.out.HotItemRetrievedResource;
import com.infra.redis.presentation.resource.out.IdempotentOrderSubmittedResource;
import com.infra.redis.presentation.resource.out.RateLimitCheckedResource;
import com.infra.redis.presentation.resource.out.RateLimitRecordRetrievedResource;
import com.infra.redis.presentation.resource.out.RedisSdkStatusRetrievedResource;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Redis Sample 表現層防腐轉換器 (Presentation Resource Assembler)
 * <p>
 * 遵循 AGENTS.md 規範：所有表現層 Resource 與應用層 Command / Result 之轉換邏輯統一集中於本類別，
 * 維持各 Resource 與 Result 嚴格作為純資料載體 (Pure Data Carrier)。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Component
public class RedisSampleResourceAssembler {

    /**
     * 將分散式鎖示範請求載體轉換為應用層命令
     *
     * @param resource 請求載體
     * @return 應用層命令
     */
    public ExecuteDistributedLockCommand toCommand(ExecuteDistributedLockResource resource) {
        return new ExecuteDistributedLockCommand(
                resource.lockKey(),
                resource.holdMillis(),
                resource.waitSeconds(),
                resource.fairLock(),
                resource.leaseSeconds()
        );
    }

    /**
     * 將高併發秒殺請求載體轉換為應用層命令
     *
     * @param resource 請求載體
     * @return 應用層命令
     */
    public SimulateFlashSaleCommand toCommand(SimulateFlashSaleResource resource) {
        return new SimulateFlashSaleCommand(
                resource.skuId(),
                resource.initialStock(),
                resource.concurrentRequests(),
                resource.useLock(),
                resource.fairLock()
        );
    }

    /**
     * 將限流檢查請求載體轉換為應用層命令
     *
     * @param resource 請求載體
     * @return 應用層命令
     */
    public CheckRateLimitCommand toCommand(CheckRateLimitResource resource) {
        return new CheckRateLimitCommand(
                resource.resourceKey(),
                resource.maxPermits(),
                resource.windowSeconds(),
                resource.attempts(),
                resource.throwOnLimit()
        );
    }

    /**
     * 將冪等防重請求載體轉換為應用層命令
     *
     * @param resource 請求載體
     * @return 應用層命令
     */
    public SubmitIdempotentOrderCommand toCommand(SubmitIdempotentOrderResource resource) {
        return new SubmitIdempotentOrderCommand(
                resource.requestId(),
                resource.ttlSeconds(),
                resource.simulateFailure()
        );
    }

    /**
     * 將熱點商品路徑參數封裝為查詢物件 ({@link GetHotItemQuery})
     *
     * @param itemId 商品編號
     * @return 熱點商品查詢物件
     */
    public GetHotItemQuery toHotItemQuery(String itemId) {
        return new GetHotItemQuery(itemId);
    }

    /**
     * 將限流紀錄查詢條件封裝為查詢物件 ({@link ListRateLimitRecordsQuery})
     *
     * @param resourceKey 可選之資源鍵名
     * @return 限流紀錄清單查詢物件
     */
    public ListRateLimitRecordsQuery toListRateLimitRecordsQuery(String resourceKey) {
        return new ListRateLimitRecordsQuery(resourceKey);
    }

    /**
     * 將搶購訂單查詢條件封裝為查詢物件 ({@link ListFlashSaleOrdersQuery})
     *
     * @param skuId 可選之商品編號
     * @return 搶購訂單查詢物件
     */
    public ListFlashSaleOrdersQuery toListFlashSaleOrdersQuery(String skuId) {
        return new ListFlashSaleOrdersQuery(skuId);
    }

    /**
     * 將分散式鎖執行結果轉換為對外回應載體
     *
     * @param result 應用層結果 DTO
     * @return 對外回應載體
     */
    public DistributedLockExecutedResource toResource(DistributedLockExecutedResult result) {
        return new DistributedLockExecutedResource(
                result.lockKey(),
                result.lockMode(),
                result.waitSeconds(),
                result.holdMillis(),
                result.elapsedMillis(),
                result.message()
        );
    }

    /**
     * 將高併發秒殺結果轉換為對外回應載體
     *
     * @param result 應用層結果 DTO
     * @return 對外回應載體
     */
    public FlashSaleSimulatedResource toResource(FlashSaleSimulatedResult result) {
        return new FlashSaleSimulatedResource(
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
                result.summary()
        );
    }

    /**
     * 將限流檢查結果轉換為對外回應載體
     *
     * @param result 應用層結果 DTO
     * @return 對外回應載體
     */
    public RateLimitCheckedResource toResource(RateLimitCheckedResult result) {
        return new RateLimitCheckedResource(
                result.resourceKey(),
                result.maxPermits(),
                result.windowSeconds(),
                result.totalAttempts(),
                result.allowedCount(),
                result.rejectedCount(),
                result.message()
        );
    }

    /**
     * 將冪等提交結果轉換為對外回應載體
     *
     * @param result 應用層結果 DTO
     * @return 對外回應載體
     */
    public IdempotentOrderSubmittedResource toResource(IdempotentOrderSubmittedResult result) {
        return new IdempotentOrderSubmittedResource(
                result.requestId(),
                result.accepted(),
                result.duplicate(),
                result.releasedOnFailure(),
                result.ttlSeconds(),
                result.message()
        );
    }

    /**
     * 將熱點商品查詢結果轉換為對外回應載體
     *
     * @param result 應用層結果 DTO
     * @return 對外回應載體
     */
    public HotItemRetrievedResource toResource(HotItemGottenResult result) {
        return new HotItemRetrievedResource(
                result.itemId(),
                result.itemName(),
                result.loadedFromDb(),
                result.loadedAt(),
                result.message()
        );
    }

    /**
     * 將限流測試紀錄 DTO 清單轉換為對外回應載體清單
     *
     * @param results 限流紀錄 DTO 清單
     * @return 回應載體清單
     */
    public List<RateLimitRecordRetrievedResource> toRateLimitRecordResources(List<RateLimitRecordGottenResult> results) {
        return results.stream()
                .map(r -> new RateLimitRecordRetrievedResource(
                        r.id(),
                        r.resourceKey(),
                        r.attemptNo(),
                        r.maxPermits(),
                        r.windowSeconds(),
                        r.allowed(),
                        r.status(),
                        r.traceId(),
                        r.remark(),
                        r.recordedAt()
                ))
                .toList();
    }

    /**
     * 將高併發秒殺壓測紀錄 DTO 清單轉換為對外回應載體清單
     *
     * @param results 秒殺壓測紀錄 DTO 清單
     * @return 回應載體清單
     */
    public List<FlashSaleRecordRetrievedResource> toFlashSaleRecordResources(List<FlashSaleRecordGottenResult> results) {
        return results.stream()
                .map(r -> new FlashSaleRecordRetrievedResource(
                        r.id(),
                        r.skuId(),
                        r.initialStock(),
                        r.concurrentRequests(),
                        r.useLock(),
                        r.lockMode(),
                        r.successCount(),
                        r.outOfStockCount(),
                        r.lockTimeoutCount(),
                        r.finalStock(),
                        r.persistedOrderCount(),
                        r.oversold(),
                        r.elapsedMillis(),
                        r.traceId(),
                        r.summary(),
                        r.recordedAt()
                ))
                .toList();
    }

    /**
     * 將搶購成功訂單 DTO 清單轉換為對外回應載體清單
     *
     * @param results 搶購訂單 DTO 清單
     * @return 回應載體清單
     */
    public List<FlashSaleOrderRetrievedResource> toFlashSaleOrderResources(List<FlashSaleOrderGottenResult> results) {
        return results.stream()
                .map(o -> new FlashSaleOrderRetrievedResource(
                        o.orderId(),
                        o.skuId(),
                        o.buyerId(),
                        o.lockMode(),
                        o.stockAfterDeduct(),
                        o.traceId(),
                        o.createdOrderAt()
                ))
                .toList();
    }

    /**
     * 將 Redis SDK 狀態查詢結果轉換為強型別回應載體
     *
     * @param result Redis SDK 狀態 DTO
     * @return 對外回應載體
     */
    public RedisSdkStatusRetrievedResource toResource(RedisSdkStatusGottenResult result) {
        return new RedisSdkStatusRetrievedResource(
                result.enabled(),
                result.keyPrefix(),
                result.lockDefaultWaitTime(),
                result.lockWatchdogTimeout(),
                result.cacheTtlJitterPercent(),
                result.lockAdapter(),
                result.rateLimiterAdapter(),
                result.cacheAdapter(),
                result.idempotencyAdapter()
        );
    }
}
