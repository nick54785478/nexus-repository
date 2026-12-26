package com.infra.redis.application.service;

import com.blcpgt.sdk.redis.application.exception.LockAcquisitionException;
import com.blcpgt.sdk.redis.application.exception.RateLimitExceededException;
import com.infra.redis.application.contract.CheckRateLimitCommand;
import com.infra.redis.application.contract.DistributedLockExecutedResult;
import com.infra.redis.application.contract.ExecuteDistributedLockCommand;
import com.infra.redis.application.contract.FlashSaleSimulatedResult;
import com.infra.redis.application.contract.IdempotentOrderSubmittedResult;
import com.infra.redis.application.contract.RateLimitCheckedResult;
import com.infra.redis.application.contract.SimulateFlashSaleCommand;
import com.infra.redis.application.contract.SubmitIdempotentOrderCommand;
import com.infra.redis.application.port.out.RedisSampleGatewayPort;
import com.infra.redis.application.port.out.RedisSampleRecordRepositoryPort;
import com.infra.redis.config.RedisSampleProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link RedisSampleCommandService} CQRS 寫端 UseCase 單元測試
 * <p>
 * 涵蓋全部 5 項命令類用例：{@code ExecuteDistributedLockUseCase}、{@code SimulateFlashSaleUseCase}、
 * {@code CheckRateLimitUseCase}、{@code ClearRateLimitRecordsUseCase}、{@code SubmitIdempotentOrderUseCase}。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RedisSampleCommandService UseCase 單元測試 (CQRS Command Side)")
class RedisSampleCommandServiceTest {

    @Mock
    private RedisSampleGatewayPort gatewayPort;

    @Mock
    private RedisSampleRecordRepositoryPort recordRepositoryPort;

    private ExecutorService executorService;
    private RedisSampleCommandService commandService;

    @BeforeEach
    void setUp() {
        executorService = Executors.newVirtualThreadPerTaskExecutor();
        commandService = new RedisSampleCommandService(
                gatewayPort, recordRepositoryPort, new RedisSampleProperties(), executorService
        );
    }

    @AfterEach
    void tearDown() {
        executorService.close();
    }

    /**
     * Feature: ExecuteDistributedLockUseCase 分散式互斥鎖多模式驗證
     * Scenario: 依命令參數路由至 Watchdog 自動續期、固定租約或公平鎖方法
     * Given gatewayPort 三種加鎖方法皆順利執行臨界區動作
     * When 分別傳入 Watchdog、固定租約與公平鎖命令呼叫 execute()
     * Then 應回傳對應的 lockMode（WATCHDOG_AUTO_RENEW / FIXED_LEASE / FAIR_WATCHDOG）
     */
    @Test
    @DisplayName("Feature: ExecuteDistributedLockUseCase - Scenario: 支援 Watchdog、固定租約與公平鎖三種模式")
    @SuppressWarnings("unchecked")
    void shouldExecuteDistributedLockAcrossAllModes() {
        when(gatewayPort.executeWithWatchdogLock(eq("sample:lock:ord-1"), eq(Duration.ofSeconds(3)), any(Supplier.class)))
                .thenAnswer(inv -> ((Supplier<?>) inv.getArgument(2)).get());
        when(gatewayPort.executeWithFixedLeaseLock(eq("sample:lock:ord-2"), eq(Duration.ofSeconds(2)), eq(Duration.ofSeconds(10)), any(Supplier.class)))
                .thenAnswer(inv -> ((Supplier<?>) inv.getArgument(3)).get());
        when(gatewayPort.executeWithFairLock(eq("sample:lock:ord-3"), eq(Duration.ofSeconds(3)), any(Supplier.class)))
                .thenAnswer(inv -> ((Supplier<?>) inv.getArgument(2)).get());

        DistributedLockExecutedResult watchdogResult = commandService.execute(
                new ExecuteDistributedLockCommand("ord-1", 0L, 3L, false, null));
        DistributedLockExecutedResult fixedResult = commandService.execute(
                new ExecuteDistributedLockCommand("ord-2", 0L, 2L, false, 10L));
        DistributedLockExecutedResult fairResult = commandService.execute(
                new ExecuteDistributedLockCommand("ord-3", 0L, null, true, null));

        assertThat(watchdogResult.lockMode()).isEqualTo("WATCHDOG_AUTO_RENEW");
        assertThat(fixedResult.lockMode()).isEqualTo("FIXED_LEASE");
        assertThat(fairResult.lockMode()).isEqualTo("FAIR_WATCHDOG");
    }

    /**
     * Feature: SimulateFlashSaleUseCase 高併發搶購零超賣驗證與真實寫入 DB 訂單表
     * Scenario: 初始庫存 10 件、500 個虛擬執行緒同時搶購且啟用分散式鎖時應嚴格寫入 10 筆訂單且零超賣
     * Given gatewayPort 以真實互斥鎖模擬分散式鎖保護並維護庫存狀態，recordRepositoryPort 累計真實寫入訂單數
     * When 呼叫 simulate(initialStock=10, concurrentRequests=500, useLock=true)
     * Then 成功搶購數必為 10、DB 訂單表實際寫入必為 10 筆、售罄攔截數必為 490、剩餘庫存為 0 且 oversold=false
     */
    @Test
    @DisplayName("Feature: SimulateFlashSaleUseCase - Scenario: 500 併發搶 10 件啟用鎖嚴格寫入 10 筆 DB 訂單零超賣")
    @SuppressWarnings("unchecked")
    void shouldPreventOversellingInHighConcurrencyFlashSaleWithLock() {
        AtomicInteger stockStore = new AtomicInteger(0);
        AtomicInteger dbOrderCounter = new AtomicInteger(0);
        ReentrantLock localMutex = new ReentrantLock();

        doAnswer(inv -> {
            stockStore.set(inv.getArgument(1));
            return null;
        }).when(gatewayPort).saveStock(anyString(), anyInt(), any(Duration.class));
        when(gatewayPort.getStock(anyString())).thenAnswer(inv -> Optional.of(stockStore.get()));
        doAnswer(inv -> {
            dbOrderCounter.incrementAndGet();
            return null;
        }).when(recordRepositoryPort).saveFlashSaleOrder(eq("SKU-1"), anyString(), eq("WATCHDOG"), anyInt(), any());
        when(recordRepositoryPort.countFlashSaleOrdersBySku("SKU-1")).thenAnswer(inv -> (long) dbOrderCounter.get());
        when(gatewayPort.executeWithWatchdogLock(eq("sample:flash-sale:lock:SKU-1"), any(Duration.class), any(Supplier.class)))
                .thenAnswer(inv -> {
                    localMutex.lock();
                    try {
                        return ((Supplier<?>) inv.getArgument(2)).get();
                    } finally {
                        localMutex.unlock();
                    }
                });

        FlashSaleSimulatedResult result = commandService.simulate(
                new SimulateFlashSaleCommand("SKU-1", 10, 500, true, false));

        assertThat(result.oversold()).isFalse();
        assertThat(result.successCount()).isEqualTo(10);
        assertThat(result.persistedOrderCount()).isEqualTo(10L);
        assertThat(result.outOfStockCount()).isEqualTo(490);
        assertThat(result.lockTimeoutCount()).isZero();
        assertThat(result.finalStock()).isZero();
        assertThat(result.lockMode()).isEqualTo("WATCHDOG");
        verify(recordRepositoryPort).clearFlashSaleOrdersBySku("SKU-1");
        verify(recordRepositoryPort).saveFlashSaleRecord(eq(result), any());
    }

    /**
     * Feature: SimulateFlashSaleUseCase 搶鎖逾時容錯統計
     * Scenario: 當搶鎖拋出 LockAcquisitionException 時計入 lockTimeoutCount 不中斷壓測
     * Given gatewayPort.executeWithFairLock 一律拋出 LockAcquisitionException
     * When 呼叫 simulate(initialStock=5, concurrentRequests=4, useLock=true, fairLock=true)
     * Then lockTimeoutCount 應等於 4 且 successCount 為 0、oversold=false
     */
    @Test
    @DisplayName("Feature: SimulateFlashSaleUseCase - Scenario: 搶鎖逾時正確計入 lockTimeoutCount")
    @SuppressWarnings("unchecked")
    void shouldCountLockTimeoutsDuringFlashSale() {
        when(gatewayPort.getStock(anyString())).thenReturn(Optional.of(5));
        when(gatewayPort.executeWithFairLock(anyString(), any(Duration.class), any(Supplier.class)))
                .thenThrow(new LockAcquisitionException("sample:flash-sale:lock:SKU-BUSY", "搶鎖逾時"));

        FlashSaleSimulatedResult result = commandService.simulate(
                new SimulateFlashSaleCommand("SKU-BUSY", 5, 4, true, true));

        assertThat(result.lockTimeoutCount()).isEqualTo(4);
        assertThat(result.successCount()).isZero();
        assertThat(result.oversold()).isFalse();
        assertThat(result.lockMode()).isEqualTo("FAIR_WATCHDOG");
    }

    /**
     * Feature: CheckRateLimitUseCase 與 ClearRateLimitRecordsUseCase 限流檢查與清空
     * Scenario: 批次連發與單次 429 攔截均應落庫；呼叫 clear() 應委派清空限流表
     * Given 前 2 次 tryAcquireRateLimit 回傳 true、後 3 次回傳 false；單次 executeWithRateLimit 拋出 429 異常
     * When 執行 check()（批次與單次）與 clear()
     * Then 批次應寫入 5 筆明細、單次 429 應先寫入 REJECTED 紀錄後拋出異常，clear() 應委派清空表
     */
    @Test
    @DisplayName("Feature: CheckRateLimitUseCase / ClearRateLimitRecordsUseCase - Scenario: 驗證批次落庫、單次 429 落庫與清空表")
    @SuppressWarnings("unchecked")
    void shouldCheckRateLimitRecordAllAttemptsAndClearRecords() {
        when(gatewayPort.tryAcquireRateLimit("sample:ratelimit:sms:1", 2L, Duration.ofSeconds(10)))
                .thenReturn(true, true, false, false, false);

        RateLimitCheckedResult batchResult = commandService.check(
                new CheckRateLimitCommand("sms:1", 2L, 10L, 5, false));

        assertThat(batchResult.totalAttempts()).isEqualTo(5);
        assertThat(batchResult.allowedCount()).isEqualTo(2);
        assertThat(batchResult.rejectedCount()).isEqualTo(3);
        verify(recordRepositoryPort, times(5)).saveRateLimitRecord(
                eq("sample:ratelimit:sms:1"), anyInt(), eq(2L), eq(10L), anyBoolean(), any(), anyString()
        );

        when(gatewayPort.executeWithRateLimit(eq("sample:ratelimit:sms:2"), eq(1L), eq(Duration.ofSeconds(10)), any(Supplier.class)))
                .thenThrow(new RateLimitExceededException("sample:ratelimit:sms:2", "請求過於頻繁"));

        assertThatThrownBy(() -> commandService.check(new CheckRateLimitCommand("sms:2", 1L, 10L, 1, true)))
                .isInstanceOf(RateLimitExceededException.class);
        verify(recordRepositoryPort).saveRateLimitRecord(
                eq("sample:ratelimit:sms:2"), eq(1), eq(1L), eq(10L), eq(false), any(), anyString()
        );

        commandService.clear();
        verify(recordRepositoryPort).clearRateLimitRecords();
    }

    /**
     * Feature: SubmitIdempotentOrderUseCase 冪等防重送與異常釋放重試
     * Scenario: 首次進入受理、重複攔截、模擬異常時主動呼叫 releaseIdempotency
     * Given gatewayPort 模擬首次成功、第二次重複、以及模擬異常後釋放鍵
     * When 分別呼叫 submit()
     * Then 首次 accepted=true；重複 duplicate=true；失敗模擬 releasedOnFailure=true 且呼叫 releaseIdempotency
     */
    @Test
    @DisplayName("Feature: SubmitIdempotentOrderUseCase - Scenario: 驗證首次受理、重複攔截與失敗主動釋放重試")
    void shouldHandleIdempotentSubmitDuplicateAndReleaseOnFailure() {
        when(gatewayPort.tryAcquireIdempotency("sample:idem:REQ-1", Duration.ofSeconds(60)))
                .thenReturn(true, false);

        IdempotentOrderSubmittedResult first = commandService.submit(
                new SubmitIdempotentOrderCommand("REQ-1", 60L, false));
        IdempotentOrderSubmittedResult second = commandService.submit(
                new SubmitIdempotentOrderCommand("REQ-1", 60L, false));

        assertThat(first.accepted()).isTrue();
        assertThat(first.duplicate()).isFalse();
        assertThat(second.accepted()).isFalse();
        assertThat(second.duplicate()).isTrue();
        verify(gatewayPort, never()).releaseIdempotency("sample:idem:REQ-1");

        when(gatewayPort.tryAcquireIdempotency("sample:idem:REQ-FAIL", Duration.ofSeconds(60)))
                .thenReturn(true);
        IdempotentOrderSubmittedResult failed = commandService.submit(
                new SubmitIdempotentOrderCommand("REQ-FAIL", 60L, true));

        assertThat(failed.accepted()).isFalse();
        assertThat(failed.releasedOnFailure()).isTrue();
        verify(gatewayPort).releaseIdempotency("sample:idem:REQ-FAIL");
    }
}
