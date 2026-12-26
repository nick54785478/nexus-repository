package com.infra.redis.presentation.rest;

import com.infra.redis.application.contract.DistributedLockExecutedResult;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link RedisSampleController} REST API 單元測試
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RedisSampleController 單元測試 (com.infra.redis)")
class RedisSampleControllerTest {

    private MockMvc mockMvc;

    @Mock
    private ExecuteDistributedLockUseCase executeDistributedLockUseCase;

    @Mock
    private SimulateFlashSaleUseCase simulateFlashSaleUseCase;

    @Mock
    private CheckRateLimitUseCase checkRateLimitUseCase;

    @Mock
    private ClearRateLimitRecordsUseCase clearRateLimitRecordsUseCase;

    @Mock
    private SubmitIdempotentOrderUseCase submitIdempotentOrderUseCase;

    @Mock
    private GetHotItemUseCase getHotItemUseCase;

    @Mock
    private ListRateLimitRecordsUseCase listRateLimitRecordsUseCase;

    @Mock
    private ListFlashSaleRecordsUseCase listFlashSaleRecordsUseCase;

    @Mock
    private ListFlashSaleOrdersUseCase listFlashSaleOrdersUseCase;

    @Mock
    private GetRedisSdkStatusUseCase getRedisSdkStatusUseCase;

    @BeforeEach
    void setUp() {
        RedisSampleController controller = new RedisSampleController(
                executeDistributedLockUseCase,
                simulateFlashSaleUseCase,
                checkRateLimitUseCase,
                clearRateLimitRecordsUseCase,
                submitIdempotentOrderUseCase,
                getHotItemUseCase,
                listRateLimitRecordsUseCase,
                listFlashSaleRecordsUseCase,
                listFlashSaleOrdersUseCase,
                getRedisSdkStatusUseCase,
                new RedisSampleResourceAssembler()
        );
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    /**
     * Feature: Redis Sample 分散式鎖與高併發秒殺 API 端點驗證
     * Scenario: 呼叫 /lock/execute 與 /concurrency/flash-sale 皆回傳標準 ApiResponse
     * Given ExecuteDistributedLockUseCase 與 SimulateFlashSaleUseCase 回傳成功結果 DTO
     * When 透過 MockMvc 呼叫兩支 POST 端點
     * Then 應回傳 HTTP 200 與預期 JSON 欄位
     */
    @Test
    @DisplayName("Feature: Redis Sample API - Scenario: 分散式鎖與高併發秒殺端點正常回應")
    void shouldExecuteLockAndFlashSaleEndpointsSuccessfully() throws Exception {
        when(executeDistributedLockUseCase.execute(any())).thenReturn(
                new DistributedLockExecutedResult("sample:lock:ord-1", "WATCHDOG_AUTO_RENEW", 3L, 200L, 205L, "OK")
        );
        when(simulateFlashSaleUseCase.simulate(any())).thenReturn(
                new FlashSaleSimulatedResult("SKU-1", 10, 10000, true, "WATCHDOG", 10, 9990, 0, 0, 10L, false, 350L, "零超賣")
        );

        mockMvc.perform(post("/api/v1/redis-sample/lock/execute")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lockKey\":\"ord-1\",\"holdMillis\":200,\"waitSeconds\":3,\"fairLock\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.lockMode").value("WATCHDOG_AUTO_RENEW"));

        mockMvc.perform(post("/api/v1/redis-sample/concurrency/flash-sale")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"skuId\":\"SKU-1\",\"initialStock\":10,\"concurrentRequests\":30,\"useLock\":true,\"fairLock\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.oversold").value(false))
                .andExpect(jsonPath("$.data.successCount").value(10));
    }

    /**
     * Feature: Redis Sample 限流、冪等、熱點快取與狀態查詢 API 驗證
     * Scenario: 呼叫 /rate-limit/check、/idempotency/submit、/cache/hot-item/{id} 與 /status 皆正常回傳
     * Given 對應單一職責 UseCase 皆回傳預期結果 DTO
     * When 透過 MockMvc 呼叫上述四支端點
     * Then 應全數回傳 HTTP 200 與對應 JSON 欄位
     */
    @Test
    @DisplayName("Feature: Redis Sample API - Scenario: 限流、冪等、熱點快取與狀態查詢端點正常回應")
    void shouldHandleRateLimitIdempotencyCacheAndStatusEndpoints() throws Exception {
        when(checkRateLimitUseCase.check(any())).thenReturn(
                new RateLimitCheckedResult("sample:ratelimit:sms:1", 3L, 10L, 5, 3, 2, "放行 3 次、攔截 2 次")
        );
        when(submitIdempotentOrderUseCase.submit(any())).thenReturn(
                new IdempotentOrderSubmittedResult("REQ-01", true, false, false, 60L, "首次受理成功")
        );
        when(getHotItemUseCase.get(new GetHotItemQuery("ITEM-01"))).thenReturn(
                new HotItemGottenResult("ITEM-01", "熱點示範商品-ITEM-01", false, 1700000000000L, "Cache Hit")
        );
        when(getRedisSdkStatusUseCase.get()).thenReturn(
                new RedisSdkStatusGottenResult(
                        true,
                        "demo-service",
                        "PT3S",
                        "PT30S",
                        10,
                        "com.blcpgt.sdk.redis.infra.adapter.RedissonDistributedLockOperatorImpl",
                        "com.blcpgt.sdk.redis.infra.adapter.RedissonRateLimiterImpl",
                        "com.blcpgt.sdk.redis.infra.adapter.RedisCacheOperatorImpl",
                        "com.blcpgt.sdk.redis.infra.adapter.RedisIdempotencyStoreImpl"
                )
        );

        mockMvc.perform(post("/api/v1/redis-sample/rate-limit/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resourceKey\":\"sms:1\",\"maxPermits\":3,\"windowSeconds\":10,\"attempts\":5,\"throwOnLimit\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.allowedCount").value(3))
                .andExpect(jsonPath("$.data.rejectedCount").value(2));

        mockMvc.perform(post("/api/v1/redis-sample/idempotency/submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestId\":\"REQ-01\",\"ttlSeconds\":60,\"simulateFailure\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accepted").value(true));

        mockMvc.perform(get("/api/v1/redis-sample/cache/hot-item/ITEM-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.itemId").value("ITEM-01"))
                .andExpect(jsonPath("$.data.loadedFromDb").value(false));

        mockMvc.perform(get("/api/v1/redis-sample/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.keyPrefix").value("demo-service"))
                .andExpect(jsonPath("$.data.enabled").value(true));
    }

    /**
     * Feature: JPA 限流與秒殺測試紀錄查詢與清空 API 驗證
     * Scenario: 呼叫查詢與清空紀錄端點皆正常回傳標準 ApiResponse
     * Given ListRateLimitRecordsUseCase 與 ListFlashSaleRecordsUseCase 回傳紀錄清單
     * When 呼叫 GET /rate-limit/records、DELETE /rate-limit/records 與 GET /concurrency/flash-sale/records
     * Then 應全數回傳 HTTP 200 並正確回應紀錄內容與觸發清空用例
     */
    @Test
    @DisplayName("Feature: Redis Sample JPA 紀錄 API - Scenario: 查詢與清空限流及秒殺測試紀錄正常回應")
    void shouldHandleJpaRecordQueryAndClearEndpoints() throws Exception {
        when(listRateLimitRecordsUseCase.list(new ListRateLimitRecordsQuery("sms:1"))).thenReturn(List.of(
                new RateLimitRecordGottenResult(1001L, "sample:ratelimit:sms:1", 1, 3L, 10L, true, "ALLOWED", "trace-1", "放行", Instant.now())
        ));
        when(listFlashSaleRecordsUseCase.list()).thenReturn(List.of(
                new FlashSaleRecordGottenResult(2001L, "SKU-1", 10, 10000, true, "WATCHDOG", 10, 9990, 0, 0, 10L, false, 120L, "trace-2", "零超賣", Instant.now())
        ));
        when(listFlashSaleOrdersUseCase.list(new ListFlashSaleOrdersQuery("SKU-1"))).thenReturn(List.of(
                new FlashSaleOrderGottenResult(3001L, "SKU-1", "BUYER-00001", "WATCHDOG", 9, "trace-2", Instant.now())
        ));

        mockMvc.perform(get("/api/v1/redis-sample/rate-limit/records").param("resourceKey", "sms:1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].status").value("ALLOWED"))
                .andExpect(jsonPath("$.data[0].id").value(1001));

        mockMvc.perform(delete("/api/v1/redis-sample/rate-limit/records"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
        verify(clearRateLimitRecordsUseCase).clear();

        mockMvc.perform(get("/api/v1/redis-sample/concurrency/flash-sale/records"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].skuId").value("SKU-1"))
                .andExpect(jsonPath("$.data[0].persistedOrderCount").value(10))
                .andExpect(jsonPath("$.data[0].oversold").value(false));

        mockMvc.perform(get("/api/v1/redis-sample/concurrency/flash-sale/orders").param("skuId", "SKU-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].orderId").value(3001))
                .andExpect(jsonPath("$.data[0].buyerId").value("BUYER-00001"));
    }
}
