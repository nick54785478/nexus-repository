package com.infra.redis.application.service;

import com.blcpgt.sdk.core.constant.TraceConstants;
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
import com.infra.redis.application.port.in.CheckRateLimitUseCase;
import com.infra.redis.application.port.in.ClearRateLimitRecordsUseCase;
import com.infra.redis.application.port.in.ExecuteDistributedLockUseCase;
import com.infra.redis.application.port.in.SimulateFlashSaleUseCase;
import com.infra.redis.application.port.in.SubmitIdempotentOrderUseCase;
import com.infra.redis.application.port.out.RedisSampleGatewayPort;
import com.infra.redis.application.port.out.RedisSampleRecordRepositoryPort;
import com.infra.redis.config.RedisSampleConfig;
import com.infra.redis.config.RedisSampleProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Redis Sample 命令應用服務 (CQRS Command Side — 遵循 AGENTS.md 3-9: {@code ... + CommandService})
 * <p>
 * <b>【CQRS 與六角形架構定位】</b><br>
 * 實作全部 5 項寫入與操作類入站用例：
 * <ul>
 *   <li>{@link ExecuteDistributedLockUseCase}：分散式互斥鎖多模式驗證（Watchdog / 固定租約 / 公平鎖）。</li>
 *   <li>{@link SimulateFlashSaleUseCase}：高併發秒殺扣庫存壓測與結果落庫。</li>
 *   <li>{@link CheckRateLimitUseCase}：分散式令牌桶限流檢查與明細落庫。</li>
 *   <li>{@link ClearRateLimitRecordsUseCase}：清空限流測試紀錄表。</li>
 *   <li>{@link SubmitIdempotentOrderUseCase}：原子冪等防重送與異常釋放重試。</li>
 * </ul>
 * 僅依賴應用層出站埠 {@link RedisSampleGatewayPort} 與 {@link RedisSampleRecordRepositoryPort}，維持與底層框架解耦。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Service
public class RedisSampleCommandService implements
        ExecuteDistributedLockUseCase,
        SimulateFlashSaleUseCase,
        CheckRateLimitUseCase,
        ClearRateLimitRecordsUseCase,
        SubmitIdempotentOrderUseCase {

    private static final Logger log = LoggerFactory.getLogger(RedisSampleCommandService.class);

    /**
     * 秒殺庫存快取保存時長（10 分鐘）
     */
    private static final Duration FLASH_SALE_STOCK_TTL = Duration.ofMinutes(10);

    /**
     * 模擬讀取後寫回前的極短業務耗時（毫秒），放大併發競爭視窗以利對比有鎖／無鎖差異
     */
    private static final long SIMULATED_DEDUCT_IO_MILLIS = 8L;

    private final RedisSampleGatewayPort gatewayPort;
    private final RedisSampleRecordRepositoryPort recordRepositoryPort;
    private final RedisSampleProperties sampleProperties;
    private final ExecutorService concurrencyExecutor;

    /**
     * 建構 Redis Sample 命令應用服務
     *
     * @param gatewayPort          出站 Redis 閘道埠
     * @param recordRepositoryPort 出站 JPA 測試紀錄儲存庫埠
     * @param sampleProperties     展示範例外部化配置屬性
     * @param concurrencyExecutor  高併發模擬執行緒池
     */
    public RedisSampleCommandService(
            RedisSampleGatewayPort gatewayPort,
            RedisSampleRecordRepositoryPort recordRepositoryPort,
            RedisSampleProperties sampleProperties,
            @Qualifier("redisSampleConcurrencyExecutor") ExecutorService concurrencyExecutor) {
        this.gatewayPort = gatewayPort;
        this.recordRepositoryPort = recordRepositoryPort;
        this.sampleProperties = sampleProperties;
        this.concurrencyExecutor = concurrencyExecutor;
    }

    /**
     * 執行分散式鎖示範：依命令參數選擇 Watchdog、固定租約或公平鎖模式並安全釋放
     *
     * @param command 分散式鎖示範命令
     * @return 分散式鎖執行結果 DTO
     */
    @Override
    public DistributedLockExecutedResult execute(ExecuteDistributedLockCommand command) {
        String rawKey = (command.lockKey() != null && !command.lockKey().isBlank())
                ? command.lockKey().trim()
                : "demo-resource";
        String lockKey = RedisSampleConfig.LOCK_DEMO_PREFIX + rawKey;
        long waitSeconds = (command.waitSeconds() != null && command.waitSeconds() >= 0)
                ? command.waitSeconds()
                : sampleProperties.getDefaultLockWaitSeconds();
        long holdMillis = Math.min(Math.max(command.holdMillis(), 0L), 30_000L);
        Duration waitTime = Duration.ofSeconds(waitSeconds);

        long startNanos = System.nanoTime();
        String lockMode;

        if (command.fairLock()) {
            lockMode = "FAIR_WATCHDOG";
            gatewayPort.executeWithFairLock(lockKey, waitTime, () -> {
                sleepSilently(holdMillis);
                return Boolean.TRUE;
            });
        } else if (command.leaseSeconds() != null && command.leaseSeconds() > 0) {
            lockMode = "FIXED_LEASE";
            gatewayPort.executeWithFixedLeaseLock(lockKey, waitTime, Duration.ofSeconds(command.leaseSeconds()), () -> {
                sleepSilently(holdMillis);
                return Boolean.TRUE;
            });
        } else {
            lockMode = "WATCHDOG_AUTO_RENEW";
            gatewayPort.executeWithWatchdogLock(lockKey, waitTime, () -> {
                sleepSilently(holdMillis);
                return Boolean.TRUE;
            });
        }

        long elapsedMillis = Duration.ofNanos(System.nanoTime() - startNanos).toMillis();
        log.info("[RedisSample-Cmd] 分散式鎖示範完成: LockKey=[{}], Mode=[{}], Hold=[{}ms], Elapsed=[{}ms]",
                lockKey, lockMode, holdMillis, elapsedMillis);

        return new DistributedLockExecutedResult(
                lockKey,
                lockMode,
                waitSeconds,
                holdMillis,
                elapsedMillis,
                String.format("成功以 %s 模式取得分散式鎖 [%s]，持鎖執行 %d ms 後已安全釋放", lockMode, lockKey, holdMillis)
        );
    }

    /**
     * 執行高併發秒殺扣庫存壓測並寫入 JPA 壓測歷史表 ({@code redis_flash_sale_record})
     *
     * @param command 秒殺壓測命令
     * @return 壓測統計結果 DTO
     */
    @Override
    public FlashSaleSimulatedResult simulate(SimulateFlashSaleCommand command) {
        String skuId = (command.skuId() != null && !command.skuId().isBlank())
                ? command.skuId().trim()
                : "SKU-FLASH-001";
        int initialStock = (command.initialStock() != null && command.initialStock() > 0)
                ? command.initialStock()
                : sampleProperties.getDefaultFlashSaleStock();
        int requestedConcurrency = (command.concurrentRequests() != null && command.concurrentRequests() > 0)
                ? command.concurrentRequests()
                : 30;
        int concurrentRequests = Math.min(requestedConcurrency, sampleProperties.getMaxConcurrentRequests());

        String stockKey = RedisSampleConfig.FLASH_SALE_STOCK_PREFIX + skuId;
        String lockKey = RedisSampleConfig.FLASH_SALE_LOCK_PREFIX + skuId;
        String lockMode = !command.useLock() ? "NONE" : (command.fairLock() ? "FAIR_WATCHDOG" : "WATCHDOG");

        gatewayPort.saveStock(stockKey, initialStock, FLASH_SALE_STOCK_TTL);

        CountDownLatch readyLatch = new CountDownLatch(concurrentRequests);
        CountDownLatch startGate = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger outOfStockCount = new AtomicInteger(0);
        AtomicInteger lockTimeoutCount = new AtomicInteger(0);

        List<Future<?>> futures = new ArrayList<>(concurrentRequests);
        Duration lockWait = Duration.ofSeconds(Math.max(sampleProperties.getDefaultLockWaitSeconds(), 5L));

        long startNanos = System.nanoTime();
        for (int i = 0; i < concurrentRequests; i++) {
            futures.add(concurrencyExecutor.submit(() -> {
                readyLatch.countDown();
                try {
                    startGate.await();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    return;
                }
                executeSingleFlashSaleAttempt(
                        command.useLock(),
                        command.fairLock(),
                        lockKey,
                        stockKey,
                        lockWait,
                        successCount,
                        outOfStockCount,
                        lockTimeoutCount
                );
            }));
        }

        awaitLatch(readyLatch);
        startGate.countDown();
        awaitAllFutures(futures);

        long elapsedMillis = Duration.ofNanos(System.nanoTime() - startNanos).toMillis();
        int finalStock = gatewayPort.getStock(stockKey).orElse(0);
        boolean oversold = successCount.get() > initialStock || finalStock < 0;

        String summary = oversold
                ? String.format("⚠️ 偵測到併發超賣！初始庫存 %d，成功扣減 %d 筆（建議開啟 useLock=true 啟用 Redis 分散式鎖）",
                        initialStock, successCount.get())
                : String.format("✅ 零超賣驗證通過！模式=[%s]，初始庫存=%d，成功搶購=%d，庫存不足=%d，搶鎖逾時=%d，剩餘庫存=%d",
                        lockMode, initialStock, successCount.get(), outOfStockCount.get(), lockTimeoutCount.get(), finalStock);

        log.info("[RedisSample-Cmd] 高併發秒殺壓測完成: Sku=[{}], Mode=[{}], Concurrency=[{}], Success=[{}], FinalStock=[{}], Oversold=[{}], Elapsed=[{}ms]",
                skuId, lockMode, concurrentRequests, successCount.get(), finalStock, oversold, elapsedMillis);

        FlashSaleSimulatedResult result = new FlashSaleSimulatedResult(
                skuId,
                initialStock,
                concurrentRequests,
                command.useLock(),
                lockMode,
                successCount.get(),
                outOfStockCount.get(),
                lockTimeoutCount.get(),
                finalStock,
                oversold,
                elapsedMillis,
                summary
        );

        recordRepositoryPort.saveFlashSaleRecord(result, MDC.get(TraceConstants.MDC_TRACE_ID_KEY));
        return result;
    }

    /**
     * 執行分散式令牌桶限流檢查，並將每次放行或 429 攔截結果持久化至 JPA 測試表 ({@code redis_rate_limit_record})
     *
     * @param command 限流檢查命令
     * @return 限流檢查結果 DTO
     */
    @Override
    public RateLimitCheckedResult check(CheckRateLimitCommand command) {
        String rawKey = (command.resourceKey() != null && !command.resourceKey().isBlank())
                ? command.resourceKey().trim()
                : "demo-api";
        String rateKey = RedisSampleConfig.RATE_LIMIT_PREFIX + rawKey;
        long maxPermits = (command.maxPermits() != null && command.maxPermits() > 0)
                ? command.maxPermits()
                : sampleProperties.getDefaultRateLimitPermits();
        long windowSeconds = (command.windowSeconds() != null && command.windowSeconds() > 0)
                ? command.windowSeconds()
                : sampleProperties.getDefaultRateLimitWindowSeconds();
        int attempts = (command.attempts() != null && command.attempts() > 0)
                ? Math.min(command.attempts(), 50)
                : 1;
        Duration window = Duration.ofSeconds(windowSeconds);
        String traceId = MDC.get(TraceConstants.MDC_TRACE_ID_KEY);

        if (attempts == 1 && command.throwOnLimit()) {
            try {
                gatewayPort.executeWithRateLimit(rateKey, maxPermits, window, () -> Boolean.TRUE);
                recordRepositoryPort.saveRateLimitRecord(
                        rateKey, 1, maxPermits, windowSeconds, true, traceId, "單次檢查放行"
                );
                return new RateLimitCheckedResult(
                        rateKey,
                        maxPermits,
                        windowSeconds,
                        1,
                        1,
                        0,
                        String.format("令牌桶限流放行（視窗 %d 秒內上限 %d 次，已寫入 DB 紀錄表）", windowSeconds, maxPermits)
                );
            } catch (RateLimitExceededException ex) {
                recordRepositoryPort.saveRateLimitRecord(
                        rateKey, 1, maxPermits, windowSeconds, false, traceId, "單次檢查觸發 429 限流攔截"
                );
                throw ex;
            }
        }

        int allowed = 0;
        int rejected = 0;
        for (int i = 1; i <= attempts; i++) {
            boolean permitted = gatewayPort.tryAcquireRateLimit(rateKey, maxPermits, window);
            if (permitted) {
                allowed++;
            } else {
                rejected++;
            }
            recordRepositoryPort.saveRateLimitRecord(
                    rateKey,
                    i,
                    maxPermits,
                    windowSeconds,
                    permitted,
                    traceId,
                    permitted ? "批次測試放行" : "批次測試觸發限流攔截"
            );
        }

        String message = String.format("連續發送 %d 次請求（上限 %d 次 / %d 秒）：放行 %d 次、限流攔截 %d 次（已全數寫入 DB 紀錄表）",
                attempts, maxPermits, windowSeconds, allowed, rejected);
        log.info("[RedisSample-Cmd] 限流檢查完成: Key=[{}], Allowed=[{}], Rejected=[{}]", rateKey, allowed, rejected);

        return new RateLimitCheckedResult(
                rateKey, maxPermits, windowSeconds, attempts, allowed, rejected, message
        );
    }

    /**
     * 清空 JPA 限流測試紀錄表 ({@code redis_rate_limit_record})
     */
    @Override
    public void clear() {
        recordRepositoryPort.clearRateLimitRecords();
        log.info("[RedisSample-Cmd] 已清空 JPA 限流測試紀錄表 (redis_rate_limit_record)");
    }

    /**
     * 執行冪等防重送提交示範：首次進入放行，重複 requestId 直接攔截；模擬失敗時主動釋放鍵允許重試
     *
     * @param command 冪等提交命令
     * @return 冪等判定結果 DTO
     */
    @Override
    public IdempotentOrderSubmittedResult submit(SubmitIdempotentOrderCommand command) {
        String requestId = (command.requestId() != null && !command.requestId().isBlank())
                ? command.requestId().trim()
                : "REQ-" + System.currentTimeMillis();
        long ttlSeconds = (command.ttlSeconds() != null && command.ttlSeconds() > 0)
                ? command.ttlSeconds()
                : sampleProperties.getDefaultIdempotencyTtlSeconds();
        String idemKey = RedisSampleConfig.IDEMPOTENCY_PREFIX + requestId;

        boolean acquired = gatewayPort.tryAcquireIdempotency(idemKey, Duration.ofSeconds(ttlSeconds));
        if (!acquired) {
            log.info("[RedisSample-Cmd] 冪等防重命中重複請求: RequestId=[{}]", requestId);
            return new IdempotentOrderSubmittedResult(
                    requestId,
                    false,
                    true,
                    false,
                    ttlSeconds,
                    String.format("攔截重複請求 [%s]（已於 %d 秒內處理過）", requestId, ttlSeconds)
            );
        }

        if (command.simulateFailure()) {
            gatewayPort.releaseIdempotency(idemKey);
            log.info("[RedisSample-Cmd] 模擬業務異常並已主動釋放冪等鍵允許重試: RequestId=[{}]", requestId);
            return new IdempotentOrderSubmittedResult(
                    requestId,
                    false,
                    false,
                    true,
                    ttlSeconds,
                    String.format("模擬業務失敗，已主動釋放冪等鍵 [%s]，相同 RequestId 可再次重試", requestId)
            );
        }

        log.info("[RedisSample-Cmd] 首次請求受理成功並寫入冪等鍵: RequestId=[{}], TTL=[{}s]", requestId, ttlSeconds);
        return new IdempotentOrderSubmittedResult(
                requestId,
                true,
                false,
                false,
                ttlSeconds,
                String.format("首次請求 [%s] 受理成功，%d 秒內重複提交將自動攔截", requestId, ttlSeconds)
        );
    }

    /**
     * 執行單筆高併發秒殺扣庫存嘗試（區分有鎖與無鎖路徑以進行對比驗證）
     *
     * @param useLock          是否啟用分散式鎖
     * @param fairLock         是否啟用公平鎖
     * @param lockKey          商品鎖鍵
     * @param stockKey         商品庫存鍵
     * @param lockWait         最長搶鎖等待時間
     * @param successCount     成功計數器
     * @param outOfStockCount  庫存不足計數器
     * @param lockTimeoutCount 搶鎖逾時計數器
     */
    private void executeSingleFlashSaleAttempt(
            boolean useLock,
            boolean fairLock,
            String lockKey,
            String stockKey,
            Duration lockWait,
            AtomicInteger successCount,
            AtomicInteger outOfStockCount,
            AtomicInteger lockTimeoutCount) {
        if (!useLock) {
            deductOneUnit(stockKey, successCount, outOfStockCount);
            return;
        }

        try {
            if (fairLock) {
                gatewayPort.executeWithFairLock(lockKey, lockWait, () -> {
                    deductOneUnit(stockKey, successCount, outOfStockCount);
                    return Boolean.TRUE;
                });
            } else {
                gatewayPort.executeWithWatchdogLock(lockKey, lockWait, () -> {
                    deductOneUnit(stockKey, successCount, outOfStockCount);
                    return Boolean.TRUE;
                });
            }
        } catch (LockAcquisitionException ex) {
            lockTimeoutCount.incrementAndGet();
        }
    }

    /**
     * 執行「讀取庫存 -> 模擬短暫 I/O -> 寫回新庫存」非原子三步驟，藉以對比加鎖前後的一致性差異
     *
     * @param stockKey        庫存快取鍵
     * @param successCount    成功計數器
     * @param outOfStockCount 庫存不足計數器
     */
    private void deductOneUnit(String stockKey, AtomicInteger successCount, AtomicInteger outOfStockCount) {
        int current = gatewayPort.getStock(stockKey).orElse(0);
        if (current <= 0) {
            outOfStockCount.incrementAndGet();
            return;
        }
        sleepSilently(SIMULATED_DEDUCT_IO_MILLIS);
        gatewayPort.saveStock(stockKey, current - 1, FLASH_SALE_STOCK_TTL);
        successCount.incrementAndGet();
    }

    /**
     * 等待 {@link CountDownLatch} 歸零，若被中斷則恢復中斷標記
     *
     * @param latch 倒數閘門
     */
    private void awaitLatch(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * 等待所有併發壓測 {@link Future} 執行結束
     *
     * @param futures 壓測任務集合
     */
    private void awaitAllFutures(List<Future<?>> futures) {
        for (Future<?> future : futures) {
            try {
                future.get();
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            } catch (ExecutionException ex) {
                log.warn("[RedisSample-Cmd] 高併發壓測單筆任務執行異常: {}",
                        ex.getCause() != null ? ex.getCause().getMessage() : ex.getMessage());
            }
        }
    }

    /**
     * 安全休眠指定毫秒數以模擬業務或 I/O 耗時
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
