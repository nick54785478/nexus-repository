package com.infra.redis.application.service;

import com.infra.redis.application.contract.FlashSaleOrderGottenResult;
import com.infra.redis.application.contract.FlashSaleRecordGottenResult;
import com.infra.redis.application.contract.GetHotItemQuery;
import com.infra.redis.application.contract.HotItemGottenResult;
import com.infra.redis.application.contract.ListFlashSaleOrdersQuery;
import com.infra.redis.application.contract.ListRateLimitRecordsQuery;
import com.infra.redis.application.contract.RateLimitRecordGottenResult;
import com.infra.redis.application.contract.RedisSdkStatusGottenResult;
import com.infra.redis.application.port.out.RedisSampleGatewayPort;
import com.infra.redis.application.port.out.RedisSampleRecordRepositoryPort;
import com.infra.redis.config.RedisSampleProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * {@link RedisSampleQueryService} CQRS 讀端 UseCase 單元測試
 * <p>
 * 涵蓋全部 4 項查詢類用例：{@code GetHotItemUseCase}、{@code ListRateLimitRecordsUseCase}、
 * {@code ListFlashSaleRecordsUseCase}、{@code GetRedisSdkStatusUseCase}。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RedisSampleQueryService UseCase 單元測試 (CQRS Query Side)")
class RedisSampleQueryServiceTest {

    @Mock
    private RedisSampleGatewayPort gatewayPort;

    @Mock
    private RedisSampleRecordRepositoryPort recordRepositoryPort;

    private RedisSampleQueryService queryService;

    @BeforeEach
    void setUp() {
        queryService = new RedisSampleQueryService(gatewayPort, recordRepositoryPort, new RedisSampleProperties());
    }

    /**
     * Feature: GetHotItemUseCase 熱點商品單飛防擊穿查詢
     * Scenario: Cache Miss 執行回源 loader（loadedFromDb=true），Cache Hit 直接回傳（loadedFromDb=false）
     * Given 第一次呼叫執行 loader 回填，第二次直接回傳既有快取物件不呼叫 loader
     * When 透過 GetHotItemQuery("ITEM-99") 呼叫兩次 get()
     * Then 第一次 loadedFromDb=true，第二次 loadedFromDb=false
     */
    @Test
    @DisplayName("Feature: GetHotItemUseCase - Scenario: 正確區分 Cache Miss 回源載入與 Cache Hit 命中")
    @SuppressWarnings("unchecked")
    void shouldDistinguishCacheMissAndCacheHitForHotItem() {
        HotItemGottenResult cachedValue = new HotItemGottenResult("ITEM-99", "熱點示範商品-ITEM-99", true, 1700000000000L, "cached");
        when(gatewayPort.getOrLoadHotItemWithLock(eq("sample:hot-item:ITEM-99"), any(Duration.class), any(Duration.class), any(Supplier.class)))
                .thenAnswer(inv -> ((Supplier<HotItemGottenResult>) inv.getArgument(3)).get())
                .thenReturn(cachedValue);

        HotItemGottenResult first = queryService.get(new GetHotItemQuery("ITEM-99"));
        HotItemGottenResult second = queryService.get(new GetHotItemQuery("ITEM-99"));

        assertThat(first.loadedFromDb()).isTrue();
        assertThat(second.loadedFromDb()).isFalse();
        assertThat(second.itemId()).isEqualTo("ITEM-99");
    }

    /**
     * Feature: ListRateLimitRecordsUseCase 與 ListFlashSaleRecordsUseCase JPA 紀錄查詢
     * Scenario: 查詢限流紀錄自動補齊前綴，且能完整回傳秒殺壓測歷史清單
     * Given recordRepositoryPort 回傳預置之限流與秒殺紀錄
     * When 分別呼叫 list(new ListRateLimitRecordsQuery("sms:1")) 與 list()
     * Then 應自動補齊為 "sample:ratelimit:sms:1" 並正確回傳兩份清單
     */
    @Test
    @DisplayName("Feature: ListRateLimitRecordsUseCase / ListFlashSaleRecordsUseCase - Scenario: 正確正規化鍵名並回傳 JPA 紀錄清單")
    void shouldListRateLimitAndFlashSaleRecords() {
        RateLimitRecordGottenResult rlRecord = new RateLimitRecordGottenResult(
                1001L, "sample:ratelimit:sms:1", 1, 3L, 10L, true, "ALLOWED", "trace-1", "批次測試放行", Instant.now()
        );
        FlashSaleRecordGottenResult fsRecord = new FlashSaleRecordGottenResult(
                2001L, "SKU-1", 10, 30, true, "WATCHDOG", 10, 20, 0, 0, 10L, false, 120L, "trace-2", "零超賣", Instant.now()
        );
        FlashSaleOrderGottenResult fsOrder = new FlashSaleOrderGottenResult(
                3001L, "SKU-1", "BUYER-00001", "WATCHDOG", 9, "trace-2", Instant.now()
        );
        when(recordRepositoryPort.findRecentRateLimitRecords("sample:ratelimit:sms:1")).thenReturn(List.of(rlRecord));
        when(recordRepositoryPort.findRecentFlashSaleRecords()).thenReturn(List.of(fsRecord));
        when(recordRepositoryPort.findFlashSaleOrders("SKU-1")).thenReturn(List.of(fsOrder));

        assertThat(queryService.list(new ListRateLimitRecordsQuery("sms:1"))).containsExactly(rlRecord);
        assertThat(queryService.list()).containsExactly(fsRecord);
        assertThat(queryService.list(new ListFlashSaleOrdersQuery("SKU-1"))).containsExactly(fsOrder);
    }

    /**
     * Feature: GetRedisSdkStatusUseCase 查詢 Redis SDK 裝配與配置狀態
     * Scenario: 透過出站閘道埠取得實際生效之 SDK 狀態 DTO
     * Given gatewayPort.getSdkStatus() 回傳預置之 RedisSdkStatusGottenResult
     * When 呼叫 get()
     * Then 應原樣回傳強型別 RedisSdkStatusGottenResult
     */
    @Test
    @DisplayName("Feature: GetRedisSdkStatusUseCase - Scenario: 正確透過出站閘道埠回傳 SDK 裝配狀態")
    void shouldReturnRedisSdkStatusFromGatewayPort() {
        RedisSdkStatusGottenResult expected = new RedisSdkStatusGottenResult(
                true, "demo-service", "PT3S", "PT30S", 10, "LockImpl", "RateImpl", "CacheImpl", "IdemImpl"
        );
        when(gatewayPort.getSdkStatus()).thenReturn(expected);

        assertThat(queryService.get()).isEqualTo(expected);
    }
}
