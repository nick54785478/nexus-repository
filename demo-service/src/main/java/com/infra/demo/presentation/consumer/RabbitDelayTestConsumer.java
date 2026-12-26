package com.infra.demo.presentation.consumer;

import com.blcpgt.sdk.core.constant.TraceConstants;
import com.blcpgt.sdk.rabbitmq.application.port.RabbitDelayPublisher;
import com.blcpgt.sdk.redis.application.exception.LockAcquisitionException;
import com.blcpgt.sdk.redis.application.port.DistributedLockOperator;
import com.infra.demo.config.RabbitMqConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;

/**
 * RabbitMQ 延遲佇列測試消費端 (RabbitMQ Delay Queue Test Consumer - Inbound Adapter)
 * <p>
 * <b>【六角架構定位】</b><br>
 * 位於表現層 ({@code presentation/consumer/})，作為驅動端配接器 (Inbound Adapter)。<br>
 * 監聽 RabbitMQ 目標工作佇列 {@value RabbitMqConfig#DELAY_WORK_QUEUE}。
 * 當訊息於 TTL 緩衝佇列完成倒數並經由 DLX 轉發後，本消費端先取得 Redis 分散式互斥鎖再處理訊息，
 * 達成「時間延遲調度 (TTL + DLX) + 分散式防併發重入」的完整閉環驗證。
 * </p>
 * <p>
 * <b>【Redis 分散式鎖與分散式鏈路追蹤】</b><br>
 * 自動從 AMQP MessageProperties 標頭提取 {@code X-Trace-Id} 注入 SLF4J {@link MDC}，
 * 並以 {@link DistributedLockOperator}（Redisson Watchdog 自動續期）依 {@code bizId} 加鎖避免同一筆延遲業務併發重入。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Component
@ConditionalOnProperty(prefix = "blcpgt.redis", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RabbitDelayTestConsumer {

    private static final Logger log = LoggerFactory.getLogger(RabbitDelayTestConsumer.class);

    /**
     * 延遲測試消費鎖鍵前綴（SDK 會自動補上 {@code <key-prefix>:lock:} 命名空間）
     */
    private static final String LOCK_KEY_PREFIX = "rabbit:delay-test:";

    /**
     * 搶鎖最長等待時間
     */
    private static final Duration LOCK_WAIT_TIME = Duration.ofSeconds(3);

    private final DistributedLockOperator distributedLockOperator;

    /**
     * 建構 RabbitMQ 延遲測試消費端
     *
     * @param distributedLockOperator Redis 分散式鎖操作介面（Redisson Watchdog 實作）
     */
    public RabbitDelayTestConsumer(DistributedLockOperator distributedLockOperator) {
        this.distributedLockOperator = distributedLockOperator;
    }

    /**
     * 監聽並消費延遲到期訊息（以 Redis 分散式鎖保護同 {@code bizId} 處理流程）
     *
     * @param payload 延遲任務載荷 (包含 bizId, content, sentAt, delaySeconds)
     * @param traceId 來自 AMQP 標頭之分散式追蹤碼 (X-Trace-Id)
     * @throws LockAcquisitionException 超過等待時間仍無法取得鎖時拋出，避免靜默確認未處理訊息
     */
    @RabbitListener(queues = RabbitMqConfig.DELAY_WORK_QUEUE)
    public void onDelayMessageReceived(@Payload Map<String, Object> payload,
                                       @Header(name = RabbitDelayPublisher.TRACE_HEADER, required = false) String traceId) {
        if (traceId != null && !traceId.isBlank()) {
            MDC.put(TraceConstants.MDC_TRACE_ID_KEY, traceId);
        }

        String lockKey = buildLockKey(payload);
        try {
            distributedLockOperator.executeWithLock(lockKey, LOCK_WAIT_TIME, () ->
                    log.info("[RabbitMQ-Consumer] ⏰ 成功取得分散式鎖 [{}] 並接收到延遲到期訊息！BizId=[{}], 內容=[{}], 延遲時長=[{}秒], TraceId=[{}]",
                            lockKey,
                            payload != null ? payload.get("bizId") : null,
                            payload != null ? payload.get("content") : null,
                            payload != null ? payload.get("delaySeconds") : null,
                            traceId)
            );
        } catch (LockAcquisitionException ex) {
            log.warn("[RabbitMQ-Consumer] 🔒 取得分散式鎖逾時，略過本次消費並交由容器錯誤處理: LockKey=[{}], BizId=[{}], TraceId=[{}]",
                    lockKey, payload != null ? payload.get("bizId") : null, traceId);
            throw ex;
        } finally {
            MDC.remove(TraceConstants.MDC_TRACE_ID_KEY);
        }
    }

    /**
     * 從延遲訊息載荷解析業務鍵並組裝分散式鎖鍵名
     *
     * @param payload 延遲訊息載荷 Map
     * @return 鎖鍵名（例如 {@code rabbit:delay-test:ORDER-999}）
     */
    private String buildLockKey(Map<String, Object> payload) {
        Object bizId = payload != null ? payload.get("bizId") : null;
        String target = (bizId != null && !String.valueOf(bizId).isBlank())
                ? String.valueOf(bizId)
                : "unknown";
        return LOCK_KEY_PREFIX + target;
    }
}
