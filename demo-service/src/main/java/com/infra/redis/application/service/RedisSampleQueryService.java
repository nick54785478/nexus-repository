package com.infra.redis.application.service;

import com.infra.redis.application.contract.FlashSaleOrderGottenResult;
import com.infra.redis.application.contract.FlashSaleRecordGottenResult;
import com.infra.redis.application.contract.GetHotItemQuery;
import com.infra.redis.application.contract.HotItemGottenResult;
import com.infra.redis.application.contract.ListFlashSaleOrdersQuery;
import com.infra.redis.application.contract.ListRateLimitRecordsQuery;
import com.infra.redis.application.contract.RateLimitRecordGottenResult;
import com.infra.redis.application.contract.RedisSdkStatusGottenResult;
import com.infra.redis.application.port.in.GetHotItemUseCase;
import com.infra.redis.application.port.in.GetRedisSdkStatusUseCase;
import com.infra.redis.application.port.in.ListFlashSaleOrdersUseCase;
import com.infra.redis.application.port.in.ListFlashSaleRecordsUseCase;
import com.infra.redis.application.port.in.ListRateLimitRecordsUseCase;
import com.infra.redis.application.port.out.RedisSampleGatewayPort;
import com.infra.redis.application.port.out.RedisSampleRecordRepositoryPort;
import com.infra.redis.config.RedisSampleConfig;
import com.infra.redis.config.RedisSampleProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Redis Sample 查詢應用服務 (CQRS Query Side — 遵循 AGENTS.md 3-9: {@code ... + QueryService})
 * <p>
 * <b>【CQRS 與六角形架構定位】</b><br>
 * 專門負責讀取端 (Query Side) 的 4 項單一職責入站查詢用例：
 * <ul>
 *   <li>{@link GetHotItemUseCase}：熱點商品單飛防擊穿純 JSON 快取查詢。</li>
 *   <li>{@link ListRateLimitRecordsUseCase}：查詢 JPA 限流測試明細表。</li>
 *   <li>{@link ListFlashSaleRecordsUseCase}：查詢 JPA 高併發秒殺壓測歷史表。</li>
 *   <li>{@link GetRedisSdkStatusUseCase}：查詢 Redis SDK 裝配與配置狀態。</li>
 * </ul>
 * 資料庫查詢方法一律宣告唯讀事務 ({@code @Transactional(readOnly = true)})。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Service
@ConditionalOnProperty(prefix = "blcpgt.redis", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RedisSampleQueryService implements
        GetHotItemUseCase,
        ListRateLimitRecordsUseCase,
        ListFlashSaleRecordsUseCase,
        ListFlashSaleOrdersUseCase,
        GetRedisSdkStatusUseCase {

    private final RedisSampleGatewayPort gatewayPort;
    private final RedisSampleRecordRepositoryPort recordRepositoryPort;
    private final RedisSampleProperties sampleProperties;

    /**
     * 建構 Redis Sample 查詢應用服務
     *
     * @param gatewayPort          出站 Redis 閘道埠
     * @param recordRepositoryPort 出站 JPA 測試紀錄儲存庫埠
     * @param sampleProperties     展示範例外部化配置屬性
     */
    public RedisSampleQueryService(
            RedisSampleGatewayPort gatewayPort,
            RedisSampleRecordRepositoryPort recordRepositoryPort,
            RedisSampleProperties sampleProperties) {
        this.gatewayPort = gatewayPort;
        this.recordRepositoryPort = recordRepositoryPort;
        this.sampleProperties = sampleProperties;
    }

    /**
     * 查詢熱點商品：透過 {@code getOrLoadWithLock} 展現單飛互斥回源與純 JSON 快取命中
     *
     * @param query 查詢熱點商品參數
     * @return 熱點商品結果 DTO
     */
    @Override
    public HotItemGottenResult get(GetHotItemQuery query) {
        String rawItemId = query != null ? query.itemId() : null;
        String normalizedId = (rawItemId != null && !rawItemId.isBlank()) ? rawItemId.trim() : "ITEM-001";
        String cacheKey = RedisSampleConfig.HOT_ITEM_CACHE_PREFIX + normalizedId;
        Duration cacheTtl = Duration.ofSeconds(sampleProperties.getHotItemCacheTtlSeconds());
        Duration lockWait = Duration.ofSeconds(sampleProperties.getDefaultLockWaitSeconds());

        AtomicBoolean loadedFromDb = new AtomicBoolean(false);
        HotItemGottenResult cachedOrLoaded = gatewayPort.getOrLoadHotItemWithLock(
                cacheKey,
                cacheTtl,
                lockWait,
                () -> {
                    loadedFromDb.set(true);
                    sleepSilently(50L);
                    return new HotItemGottenResult(
                            normalizedId,
                            "熱點示範商品-" + normalizedId,
                            true,
                            System.currentTimeMillis(),
                            "單飛回源載入並寫入純 JSON 快取"
                    );
                }
        );

        boolean fromDb = loadedFromDb.get();
        String message = fromDb
                ? "Cache Miss -> 透過 DistributedLockOperator 單飛回源載入並回填純 JSON 快取（含 TTL Jitter）"
                : "Cache Hit -> 直接命中 Redis 純 JSON 快取，未打向資料庫";
        return new HotItemGottenResult(
                cachedOrLoaded.itemId(),
                cachedOrLoaded.itemName(),
                fromDb,
                cachedOrLoaded.loadedAt(),
                message
        );
    }

    /**
     * 查詢最近限流測試紀錄（唯讀事務；自動補齊 {@code sample:ratelimit:} 前綴）
     *
     * @param query 限流紀錄查詢條件
     * @return 限流測試紀錄 DTO 清單
     */
    @Override
    @Transactional(readOnly = true)
    public List<RateLimitRecordGottenResult> list(ListRateLimitRecordsQuery query) {
        String normalizedKey = normalizeRateLimitFilterKey(query != null ? query.resourceKey() : null);
        return recordRepositoryPort.findRecentRateLimitRecords(normalizedKey);
    }

    /**
     * 查詢最近高併發秒殺壓測紀錄（唯讀事務）
     *
     * @return 秒殺壓測紀錄 DTO 清單
     */
    @Override
    @Transactional(readOnly = true)
    public List<FlashSaleRecordGottenResult> list() {
        return recordRepositoryPort.findRecentFlashSaleRecords();
    }

    /**
     * 查詢寫入 JPA 表 ({@code redis_flash_sale_order}) 之搶購成功訂單明細（唯讀事務）
     *
     * @param query 查詢條件（可選依 {@code skuId} 篩選）
     * @return 搶購成功訂單 DTO 清單
     */
    @Override
    @Transactional(readOnly = true)
    public List<FlashSaleOrderGottenResult> list(ListFlashSaleOrdersQuery query) {
        return recordRepositoryPort.findFlashSaleOrders(query != null ? query.skuId() : null);
    }

    /**
     * 查詢當前裝配之 Redis SDK 配置與 Adapter 狀態
     *
     * @return Redis SDK 狀態 DTO
     */
    @Override
    public RedisSdkStatusGottenResult get() {
        return gatewayPort.getSdkStatus();
    }

    /**
     * 正規化限流查詢篩選鍵名：未帶 {@code sample:ratelimit:} 前綴時自動補齊
     *
     * @param resourceKey 原始查詢參數
     * @return 正規化後鍵名（空白時回傳 {@code null} 表示不篩選）
     */
    private String normalizeRateLimitFilterKey(String resourceKey) {
        if (resourceKey == null || resourceKey.isBlank()) {
            return null;
        }
        String trimmed = resourceKey.trim();
        return trimmed.startsWith(RedisSampleConfig.RATE_LIMIT_PREFIX)
                ? trimmed
                : RedisSampleConfig.RATE_LIMIT_PREFIX + trimmed;
    }

    /**
     * 安全休眠指定毫秒數以模擬回源資料庫查詢延遲
     *
     * @param millis 休眠毫秒數
     */
    private void sleepSilently(long millis) {
        if (millis <= 0) {
            return;
        }
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
