package com.infra.redis.presentation.rest;

import com.blcpgt.sdk.core.model.ApiResponse;
import com.infra.redis.application.contract.DistributedLockExecutedResult;
import com.infra.redis.application.contract.FlashSaleOrderGottenResult;
import com.infra.redis.application.contract.FlashSaleRecordGottenResult;
import com.infra.redis.application.contract.FlashSaleSimulatedResult;
import com.infra.redis.application.contract.HotItemGottenResult;
import com.infra.redis.application.contract.IdempotentOrderSubmittedResult;
import com.infra.redis.application.contract.RateLimitCheckedResult;
import com.infra.redis.application.contract.RateLimitRecordGottenResult;
import com.infra.redis.application.contract.RedisSdkStatusGottenResult;
import com.infra.redis.application.port.in.CheckRateLimitUseCase;
import com.infra.redis.application.port.in.ClearRateLimitRecordsUseCase;
import com.infra.redis.application.port.in.ExecuteDistributedLockUseCase;
import com.infra.redis.application.port.in.GetHotItemUseCase;
import com.infra.redis.application.port.in.GetRedisSdkStatusUseCase;
import com.infra.redis.application.port.in.ListFlashSaleOrdersUseCase;
import com.infra.redis.application.port.in.ListFlashSaleRecordsUseCase;
import com.infra.redis.application.port.in.ListRateLimitRecordsUseCase;
import com.infra.redis.application.port.in.SimulateFlashSaleUseCase;
import com.infra.redis.application.port.in.SubmitIdempotentOrderUseCase;
import com.infra.redis.presentation.assembler.RedisSampleResourceAssembler;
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
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Redis SDK 獨立測試範例控制器 (Redis Sample Controller — Inbound Adapter)
 * <p>
 * <b>【CQRS 與六角形架構定位】</b><br>
 * 嚴格遵循 AGENTS.md 規範：表現層僅依賴單一職責的 CQRS 寫端／讀端入站用例（{@code UseCase}）
 * 與表現層防腐轉換器（{@link RedisSampleResourceAssembler}），不直接依賴任何基礎設施 SDK 或 JPA 元件。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Tag(name = "5. Redis Sample 獨立測試範例 (com.infra.redis)", description = "獨立驗證 blcpgt-infra-starter-redis 分散式鎖 (Watchdog/公平鎖)、高併發秒殺扣庫存、分散式令牌桶限流、冪等防重與熱點快取防擊穿")
@RestController
@RequestMapping("/api/v1/redis-sample")
@ConditionalOnProperty(prefix = "blcpgt.redis", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RedisSampleController {

    private final ExecuteDistributedLockUseCase executeDistributedLockUseCase;
    private final SimulateFlashSaleUseCase simulateFlashSaleUseCase;
    private final CheckRateLimitUseCase checkRateLimitUseCase;
    private final ClearRateLimitRecordsUseCase clearRateLimitRecordsUseCase;
    private final SubmitIdempotentOrderUseCase submitIdempotentOrderUseCase;
    private final GetHotItemUseCase getHotItemUseCase;
    private final ListRateLimitRecordsUseCase listRateLimitRecordsUseCase;
    private final ListFlashSaleRecordsUseCase listFlashSaleRecordsUseCase;
    private final ListFlashSaleOrdersUseCase listFlashSaleOrdersUseCase;
    private final GetRedisSdkStatusUseCase getRedisSdkStatusUseCase;
    private final RedisSampleResourceAssembler resourceAssembler;

    /**
     * 建構 Redis Sample 控制器（注入拆分後的單一職責 CQRS Command / Query UseCase）
     *
     * @param executeDistributedLockUseCase 分散式鎖執行用例
     * @param simulateFlashSaleUseCase      高併發秒殺壓測用例
     * @param checkRateLimitUseCase         分散式限流檢查用例
     * @param clearRateLimitRecordsUseCase  清空限流紀錄表用例
     * @param submitIdempotentOrderUseCase  冪等防重提交用例
     * @param getHotItemUseCase             熱點商品防擊穿查詢用例
     * @param listRateLimitRecordsUseCase   查詢限流紀錄清單用例
     * @param listFlashSaleRecordsUseCase   查詢秒殺壓測紀錄清單用例
     * @param listFlashSaleOrdersUseCase    查詢搶購成功訂單明細用例
     * @param getRedisSdkStatusUseCase      查詢 Redis SDK 狀態用例
     * @param resourceAssembler             表現層防腐轉換器
     */
    public RedisSampleController(
            ExecuteDistributedLockUseCase executeDistributedLockUseCase,
            SimulateFlashSaleUseCase simulateFlashSaleUseCase,
            CheckRateLimitUseCase checkRateLimitUseCase,
            ClearRateLimitRecordsUseCase clearRateLimitRecordsUseCase,
            SubmitIdempotentOrderUseCase submitIdempotentOrderUseCase,
            GetHotItemUseCase getHotItemUseCase,
            ListRateLimitRecordsUseCase listRateLimitRecordsUseCase,
            ListFlashSaleRecordsUseCase listFlashSaleRecordsUseCase,
            ListFlashSaleOrdersUseCase listFlashSaleOrdersUseCase,
            GetRedisSdkStatusUseCase getRedisSdkStatusUseCase,
            RedisSampleResourceAssembler resourceAssembler) {
        this.executeDistributedLockUseCase = executeDistributedLockUseCase;
        this.simulateFlashSaleUseCase = simulateFlashSaleUseCase;
        this.checkRateLimitUseCase = checkRateLimitUseCase;
        this.clearRateLimitRecordsUseCase = clearRateLimitRecordsUseCase;
        this.submitIdempotentOrderUseCase = submitIdempotentOrderUseCase;
        this.getHotItemUseCase = getHotItemUseCase;
        this.listRateLimitRecordsUseCase = listRateLimitRecordsUseCase;
        this.listFlashSaleRecordsUseCase = listFlashSaleRecordsUseCase;
        this.listFlashSaleOrdersUseCase = listFlashSaleOrdersUseCase;
        this.getRedisSdkStatusUseCase = getRedisSdkStatusUseCase;
        this.resourceAssembler = resourceAssembler;
    }

    /**
     * 驗證分散式互斥鎖（Watchdog 自動續期 / 固定租約 / 公平鎖）
     *
     * @param request 分散式鎖請求參數
     * @return 統一 API 回應
     */
    @Operation(
            summary = "1. 分散式鎖驗證 (Watchdog / 固定租約 / 公平鎖)",
            description = "呼叫 DistributedLockOperator 對指定 lockKey 加鎖並模擬持鎖耗時；同時發起兩個相同 lockKey 請求可實測搶鎖排隊或 429 逾時保護"
    )
    @PostMapping("/lock/execute")
    public ApiResponse<DistributedLockExecutedResource> executeDistributedLock(
            @RequestBody ExecuteDistributedLockResource request) {
        DistributedLockExecutedResult result = executeDistributedLockUseCase.execute(
                resourceAssembler.toCommand(request)
        );
        return ApiResponse.success(resourceAssembler.toResource(result));
    }

    /**
     * 驗證高併發秒殺扣庫存（可切換有鎖 vs 無鎖即時對比超賣現象）
     *
     * @param request 高併發模擬請求參數
     * @return 統一 API 回應
     */
    @Operation(
            summary = "2. 高併發電商搶購壓測 (支援 10,000 搶 10 真實寫入 DB 訂單表)",
            description = "以 JDK 21 虛擬執行緒搭配 CountDownLatch 同時齊發（最高 10,000 併發），每搶購成功 1 件皆真實 INSERT 至 JPA 表 redis_flash_sale_order；useLock=true 嚴格僅寫入初始庫存筆數（0 超賣），切為 false 可直觀觀察超賣髒單"
    )
    @PostMapping("/concurrency/flash-sale")
    public ApiResponse<FlashSaleSimulatedResource> simulateFlashSale(
            @RequestBody SimulateFlashSaleResource request) {
        FlashSaleSimulatedResult result = simulateFlashSaleUseCase.simulate(
                resourceAssembler.toCommand(request)
        );
        return ApiResponse.success(resourceAssembler.toResource(result));
    }

    /**
     * 查詢 JPA 資料庫保存之高併發秒殺壓測歷史紀錄（Table: {@code redis_flash_sale_record}）
     *
     * @return 統一 API 回應
     */
    @Operation(
            summary = "2-1. 查詢高併發秒殺壓測 JPA 歷史紀錄 (redis_flash_sale_record)",
            description = "查詢寫入 H2/JPA 資料庫之最近 20 筆秒殺壓測紀錄，便於對比有鎖 (useLock=true) 與無鎖 (useLock=false) 超賣差異"
    )
    @GetMapping("/concurrency/flash-sale/records")
    public ApiResponse<List<FlashSaleRecordRetrievedResource>> listFlashSaleRecords() {
        List<FlashSaleRecordGottenResult> results = listFlashSaleRecordsUseCase.list();
        return ApiResponse.success(resourceAssembler.toFlashSaleRecordResources(results));
    }

    /**
     * 查詢 JPA 訂單表 ({@code redis_flash_sale_order}) 實際寫入之搶購成功訂單明細
     *
     * @param skuId 可選之商品編號篩選條件（留空查詢最新 100 筆）
     * @return 統一 API 回應
     */
    @Operation(
            summary = "2-2. 查詢搶購成功 DB 訂單明細表 (redis_flash_sale_order)",
            description = "直接查詢寫入 H2/JPA 資料庫之搶購成功訂單明細，驗證 10,000 搶 10 時有鎖模式僅寫入 10 筆，無鎖模式則出現大量超賣訂單"
    )
    @GetMapping("/concurrency/flash-sale/orders")
    public ApiResponse<List<FlashSaleOrderRetrievedResource>> listFlashSaleOrders(
            @Parameter(description = "可選之商品編號（例如 SKU-10K-LOCKED）", example = "SKU-10K-LOCKED")
            @RequestParam(required = false) String skuId) {
        List<FlashSaleOrderGottenResult> results = listFlashSaleOrdersUseCase.list(
                resourceAssembler.toListFlashSaleOrdersQuery(skuId)
        );
        return ApiResponse.success(resourceAssembler.toFlashSaleOrderResources(results));
    }

    /**
     * 驗證分散式令牌桶限流
     *
     * @param request 限流檢查請求參數
     * @return 統一 API 回應
     */
    @Operation(
            summary = "3. 分散式令牌桶限流驗證 (RateLimiter)",
            description = "驗證 Redisson RRateLimiter 全域令牌桶限流：attempts>1 回傳放行與拒載統計；attempts=1 且 throwOnLimit=true 超限將直接由 GlobalExceptionHandler 回傳標準 429 ApiResponse"
    )
    @PostMapping("/rate-limit/check")
    public ApiResponse<RateLimitCheckedResource> checkRateLimit(
            @RequestBody CheckRateLimitResource request) {
        RateLimitCheckedResult result = checkRateLimitUseCase.check(
                resourceAssembler.toCommand(request)
        );
        return ApiResponse.success(resourceAssembler.toResource(result));
    }

    /**
     * 查詢 JPA 資料庫保存之限流測試明細（Table: {@code redis_rate_limit_record}）
     *
     * @param resourceKey 可選之資源鍵名篩選條件（例如 {@code sms:0912345678}）
     * @return 統一 API 回應
     */
    @Operation(
            summary = "3-1. 查詢限流測試 JPA 紀錄表 (redis_rate_limit_record)",
            description = "查詢寫入 H2/JPA 資料庫之最近 50 筆限流放行 (ALLOWED) 與攔截 (REJECTED) 明細，可選以 resourceKey 篩選"
    )
    @GetMapping("/rate-limit/records")
    public ApiResponse<List<RateLimitRecordRetrievedResource>> listRateLimitRecords(
            @Parameter(description = "可選之限流資源鍵名（例如 sms:0912345678）", example = "sms:0912345678")
            @RequestParam(required = false) String resourceKey) {
        List<RateLimitRecordGottenResult> results = listRateLimitRecordsUseCase.list(
                resourceAssembler.toListRateLimitRecordsQuery(resourceKey)
        );
        return ApiResponse.success(resourceAssembler.toRateLimitRecordResources(results));
    }

    /**
     * 清空 JPA 限流測試紀錄表，方便開始下一輪限流壓測
     *
     * @return 統一 API 回應
     */
    @Operation(
            summary = "3-2. 清空限流測試 JPA 紀錄表",
            description = "批次清空 redis_rate_limit_record 測試資料，便於重新執行下一輪限流驗證"
    )
    @DeleteMapping("/rate-limit/records")
    public ApiResponse<String> clearRateLimitRecords() {
        clearRateLimitRecordsUseCase.clear();
        return ApiResponse.success("已清空 redis_rate_limit_record 限流測試紀錄表");
    }

    /**
     * 驗證原子冪等防重送與異常釋放重試
     *
     * @param request 冪等請求參數
     * @return 統一 API 回應
     */
    @Operation(
            summary = "4. 冪等防重送驗證 (IdempotencyStore)",
            description = "重複傳送相同 requestId 驗證 SET NX EX 攔截效果；將 simulateFailure 設為 true 可驗證失敗主動 release() 讓後續重試重新進入"
    )
    @PostMapping("/idempotency/submit")
    public ApiResponse<IdempotentOrderSubmittedResource> submitIdempotentOrder(
            @RequestBody SubmitIdempotentOrderResource request) {
        IdempotentOrderSubmittedResult result = submitIdempotentOrderUseCase.submit(
                resourceAssembler.toCommand(request)
        );
        return ApiResponse.success(resourceAssembler.toResource(result));
    }

    /**
     * 驗證熱點商品單飛防擊穿純 JSON 快取
     *
     * @param itemId 商品編號
     * @return 統一 API 回應
     */
    @Operation(
            summary = "5. 熱點商品單飛防擊穿快取驗證 (CacheOperator.getOrLoadWithLock)",
            description = "首次查詢回源載入並以純 JSON（含隨機 TTL Jitter）寫入 Redis；再次查詢直接命中快取（loadedFromDb=false）"
    )
    @GetMapping("/cache/hot-item/{itemId}")
    public ApiResponse<HotItemRetrievedResource> getHotItem(
            @Parameter(description = "熱點商品編號", example = "ITEM-HOT-001")
            @PathVariable String itemId) {
        HotItemGottenResult result = getHotItemUseCase.get(
                resourceAssembler.toHotItemQuery(itemId)
        );
        return ApiResponse.success(resourceAssembler.toResource(result));
    }

    /**
     * 檢視當前裝配之 Redis SDK 配置屬性與四大 Port 實作類別
     *
     * @return Redis SDK 運行狀態回應載體
     */
    @Operation(
            summary = "6. 查詢當前 Redis SDK 裝配與 Watchdog 配置狀態",
            description = "透過應用層查詢用例取得實際生效之命名空間前綴、Watchdog 設定與四大 Port Adapter 類別名稱"
    )
    @GetMapping("/status")
    public ApiResponse<RedisSdkStatusRetrievedResource> getSdkStatus() {
        RedisSdkStatusGottenResult result = getRedisSdkStatusUseCase.get();
        return ApiResponse.success(resourceAssembler.toResource(result));
    }
}
