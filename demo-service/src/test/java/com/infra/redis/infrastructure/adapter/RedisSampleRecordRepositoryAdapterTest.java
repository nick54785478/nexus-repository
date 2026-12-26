package com.infra.redis.infrastructure.adapter;

import com.blcpgt.sdk.id.application.port.IdGenerator;
import com.infra.redis.application.contract.FlashSaleOrderGottenResult;
import com.infra.redis.application.contract.FlashSaleRecordGottenResult;
import com.infra.redis.application.contract.FlashSaleSimulatedResult;
import com.infra.redis.application.contract.RateLimitRecordGottenResult;
import com.infra.redis.infrastructure.persistence.flashsale.entity.FlashSaleOrderJpaEntity;
import com.infra.redis.infrastructure.persistence.flashsale.entity.FlashSaleRecordJpaEntity;
import com.infra.redis.infrastructure.persistence.flashsale.repository.FlashSaleOrderJpaRepository;
import com.infra.redis.infrastructure.persistence.flashsale.repository.FlashSaleRecordJpaRepository;
import com.infra.redis.infrastructure.persistence.ratelimit.entity.RateLimitRecordJpaEntity;
import com.infra.redis.infrastructure.persistence.ratelimit.repository.RateLimitRecordJpaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link RedisSampleRecordRepositoryAdapter} 出站持久化適配器單元測試
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RedisSampleRecordRepositoryAdapter JPA 持久化適配器單元測試")
class RedisSampleRecordRepositoryAdapterTest {

    @Mock
    private RateLimitRecordJpaRepository rateLimitRecordJpaRepository;

    @Mock
    private FlashSaleRecordJpaRepository flashSaleRecordJpaRepository;

    @Mock
    private FlashSaleOrderJpaRepository flashSaleOrderJpaRepository;

    @Mock
    private IdGenerator idGenerator;

    private RedisSampleRecordRepositoryAdapter adapter;

    @BeforeEach
    void setUp() {
        adapter = new RedisSampleRecordRepositoryAdapter(
                rateLimitRecordJpaRepository,
                flashSaleRecordJpaRepository,
                flashSaleOrderJpaRepository,
                idGenerator
        );
    }

    /**
     * Feature: 限流測試紀錄寫入、篩選查詢與清空
     * Scenario: 寫入限流紀錄時使用雪花 ID 並正確標註 ALLOWED/REJECTED 狀態，查詢與清空均正確委派至 JPA Repository
     * Given IdGenerator 回傳雪花主鍵 9001L
     * When 呼叫 saveRateLimitRecord、findRecentRateLimitRecords 與 clearRateLimitRecords
     * Then 應正確建立 RateLimitRecordJpaEntity 寫入資料庫，並完成 DTO 映射與批次清空
     */
    @Test
    @DisplayName("Feature: 限流紀錄 JPA 持久化 - Scenario: 正確指派雪花主鍵寫入、查詢與清空限流表")
    void shouldSaveQueryAndClearRateLimitRecords() {
        when(idGenerator.nextId()).thenReturn(9001L);

        adapter.saveRateLimitRecord("sample:ratelimit:sms:1", 2, 3L, 10L, false, "trace-99", "超限攔截");

        ArgumentCaptor<RateLimitRecordJpaEntity> captor = ArgumentCaptor.forClass(RateLimitRecordJpaEntity.class);
        verify(rateLimitRecordJpaRepository).save(captor.capture());
        RateLimitRecordJpaEntity saved = captor.getValue();
        assertThat(saved.getId()).isEqualTo(9001L);
        assertThat(saved.getStatus()).isEqualTo("REJECTED");
        assertThat(saved.getAllowed()).isFalse();
        assertThat(saved.getTraceId()).isEqualTo("trace-99");

        when(rateLimitRecordJpaRepository.findTop50ByResourceKeyOrderByRecordedAtDesc("sample:ratelimit:sms:1"))
                .thenReturn(List.of(saved));
        List<RateLimitRecordGottenResult> results = adapter.findRecentRateLimitRecords("sample:ratelimit:sms:1");
        assertThat(results).hasSize(1);
        assertThat(results.getFirst().status()).isEqualTo("REJECTED");

        adapter.clearRateLimitRecords();
        verify(rateLimitRecordJpaRepository).deleteAllInBatch();
    }

    /**
     * Feature: 高併發秒殺壓測紀錄寫入與歷史查詢
     * Scenario: 寫入秒殺壓測結果時使用雪花 ID 並映射完整欄位至 FlashSaleRecordJpaEntity
     * Given IdGenerator 回傳雪花主鍵 9002L 與秒殺模擬結果 DTO
     * When 呼叫 saveFlashSaleRecord 與 findRecentFlashSaleRecords
     * Then 應正確持久化並於查詢時還原為 FlashSaleRecordGottenResult
     */
    @Test
    @DisplayName("Feature: 秒殺紀錄 JPA 持久化 - Scenario: 正確寫入與查詢高併發壓測歷史")
    void shouldSaveAndQueryFlashSaleRecords() {
        when(idGenerator.nextId()).thenReturn(9002L, 9003L);
        FlashSaleSimulatedResult sim = new FlashSaleSimulatedResult(
                "SKU-1", 10, 30, true, "WATCHDOG", 10, 20, 0, 0, 10L, false, 180L, "零超賣"
        );

        adapter.saveFlashSaleRecord(sim, "trace-fs-1");

        ArgumentCaptor<FlashSaleRecordJpaEntity> captor = ArgumentCaptor.forClass(FlashSaleRecordJpaEntity.class);
        verify(flashSaleRecordJpaRepository).save(captor.capture());
        FlashSaleRecordJpaEntity entity = captor.getValue();
        assertThat(entity.getId()).isEqualTo(9002L);
        assertThat(entity.getOversold()).isFalse();
        assertThat(entity.getSuccessCount()).isEqualTo(10);
        assertThat(entity.getPersistedOrderCount()).isEqualTo(10L);

        FlashSaleRecordJpaEntity persisted = new FlashSaleRecordJpaEntity(
                9002L, "SKU-1", 10, 30, true, "WATCHDOG", 10, 20, 0, 0, 10L, false, 180L, "trace-fs-1", "零超賣", Instant.now()
        );
        when(flashSaleRecordJpaRepository.findTop20ByOrderByRecordedAtDesc()).thenReturn(List.of(persisted));

        List<FlashSaleRecordGottenResult> history = adapter.findRecentFlashSaleRecords();
        assertThat(history).hasSize(1);
        assertThat(history.getFirst().skuId()).isEqualTo("SKU-1");
        assertThat(history.getFirst().persistedOrderCount()).isEqualTo(10L);
        assertThat(history.getFirst().oversold()).isFalse();

        // 驗證搶購訂單明細表 (redis_flash_sale_order) 寫入、統計、查詢與清除
        adapter.saveFlashSaleOrder("SKU-1", "BUYER-00001", "WATCHDOG", 9, "trace-fs-1");
        ArgumentCaptor<FlashSaleOrderJpaEntity> orderCaptor = ArgumentCaptor.forClass(FlashSaleOrderJpaEntity.class);
        verify(flashSaleOrderJpaRepository).save(orderCaptor.capture());
        assertThat(orderCaptor.getValue().getId()).isEqualTo(9003L);
        assertThat(orderCaptor.getValue().getBuyerId()).isEqualTo("BUYER-00001");

        when(flashSaleOrderJpaRepository.countBySkuId("SKU-1")).thenReturn(10L);
        when(flashSaleOrderJpaRepository.findTop100BySkuIdOrderByCreatedOrderAtAsc("SKU-1"))
                .thenReturn(List.of(orderCaptor.getValue()));
        assertThat(adapter.countFlashSaleOrdersBySku("SKU-1")).isEqualTo(10L);
        List<FlashSaleOrderGottenResult> orders = adapter.findFlashSaleOrders("SKU-1");
        assertThat(orders).hasSize(1);
        assertThat(orders.getFirst().buyerId()).isEqualTo("BUYER-00001");

        adapter.clearFlashSaleOrdersBySku("SKU-1");
        verify(flashSaleOrderJpaRepository).deleteBySkuId("SKU-1");
    }
}
