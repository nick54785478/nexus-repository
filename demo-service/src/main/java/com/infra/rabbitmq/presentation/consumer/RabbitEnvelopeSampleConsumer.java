package com.infra.rabbitmq.presentation.consumer;

import com.blcpgt.sdk.core.constant.TraceConstants;
import com.blcpgt.sdk.rabbitmq.application.contract.DelayTaskEnvelope;
import com.blcpgt.sdk.rabbitmq.iface.BaseEventListener;
import com.blcpgt.sdk.redis.application.exception.LockAcquisitionException;
import com.blcpgt.sdk.redis.application.port.DistributedLockOperator;
import com.infra.rabbitmq.application.contract.DelaySampleTriggeredEvent;
import com.infra.rabbitmq.config.RabbitSampleTopologyConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;

/**
 * RabbitMQ 標準外殼 ({@link DelayTaskEnvelope}) 延遲範例消費端 (繼承 SDK {@link BaseEventListener})
 * <p>
 * 示範繼承 {@code BaseEventListener<DelayTaskEnvelope<DelaySampleTriggeredEvent>>} 時，
 * 父類自動保留巢狀泛型結構並反序列化為強型別 {@link DelaySampleTriggeredEvent} 載荷。
 * </p>
 * <p>
 * <b>【Redis 分散式鎖保護 (Watchdog 自動續期)】</b><br>
 * 消費時透過 {@link DistributedLockOperator} 優先依 {@link DelayTaskEnvelope#getTaskId()}（缺省時退回載荷 {@code bizId}）
 * 加鎖保護，防止相同延遲任務外殼被併發重複處理。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Component
@ConditionalOnProperty(prefix = "blcpgt.redis", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RabbitEnvelopeSampleConsumer extends BaseEventListener<DelayTaskEnvelope<DelaySampleTriggeredEvent>> {

    private static final Logger log = LoggerFactory.getLogger(RabbitEnvelopeSampleConsumer.class);

    /**
     * 外殼延遲消費鎖鍵前綴（SDK 會自動補上 {@code <key-prefix>:lock:} 命名空間）
     */
    private static final String LOCK_KEY_PREFIX = "rabbit:envelope-sample:";

    /**
     * 搶鎖最長等待時間
     */
    private static final Duration LOCK_WAIT_TIME = Duration.ofSeconds(3);

    private final DistributedLockOperator distributedLockOperator;

    /**
     * 建構 RabbitMQ 標準外殼延遲範例消費端
     *
     * @param objectMapper            Jackson 3 物件對應器（交由父類進行巢狀泛型反序列化）
     * @param distributedLockOperator Redis 分散式鎖操作介面（Redisson Watchdog 實作）
     */
    public RabbitEnvelopeSampleConsumer(ObjectMapper objectMapper, DistributedLockOperator distributedLockOperator) {
        super(objectMapper);
        this.distributedLockOperator = distributedLockOperator;
    }

    /**
     * 宣告本消費端監聽之 RabbitMQ 外殼工作佇列名稱
     *
     * @return 工作佇列名稱
     */
    @Override
    public String getQueue() {
        return RabbitSampleTopologyConfig.SAMPLE_ENVELOPE_DELAY_WORK_QUEUE;
    }

    /**
     * 處理反序列化完成之延遲任務外殼（以 Redis 分散式鎖保護單一任務執行）
     *
     * @param envelope 標準延遲任務外殼（內含強型別 {@link DelaySampleTriggeredEvent}）
     * @throws LockAcquisitionException 超過等待時間仍無法取得鎖時拋出
     */
    @Override
    protected void handle(DelayTaskEnvelope<DelaySampleTriggeredEvent> envelope) {
        DelaySampleTriggeredEvent payload = envelope.getPayload();
        String lockKey = buildLockKey(envelope);
        String traceId = MDC.get(TraceConstants.MDC_TRACE_ID_KEY);

        try {
            distributedLockOperator.executeWithLock(lockKey, LOCK_WAIT_TIME, () ->
                    log.info("[RabbitEnvelopeSampleConsumer] ⏰ 成功取得分散式鎖 [{}] 並接收到 DelayTaskEnvelope 延遲到期訊息！TaskId=[{}], TaskType=[{}], BizId=[{}], Content=[{}], TraceId=[{}]",
                            lockKey,
                            envelope.getTaskId(),
                            envelope.getTaskType(),
                            payload != null ? payload.getBizId() : null,
                            payload != null ? payload.getContent() : null,
                            traceId)
            );
        } catch (LockAcquisitionException ex) {
            log.warn("[RabbitEnvelopeSampleConsumer] 🔒 取得分散式鎖逾時，略過本次消費並交由容器錯誤處理: LockKey=[{}], TaskId=[{}], TraceId=[{}]",
                    lockKey, envelope.getTaskId(), traceId);
            throw ex;
        }
    }

    /**
     * 依任務外殼識別碼組裝分散式鎖鍵名（優先採用 {@code taskId}，缺省時回退至載荷 {@code bizId}）
     *
     * @param envelope 標準延遲任務外殼
     * @return 鎖鍵名（例如 {@code rabbit:envelope-sample:<taskId>}）
     */
    private String buildLockKey(DelayTaskEnvelope<DelaySampleTriggeredEvent> envelope) {
        if (envelope != null && envelope.getTaskId() != null && !envelope.getTaskId().isBlank()) {
            return LOCK_KEY_PREFIX + envelope.getTaskId();
        }
        DelaySampleTriggeredEvent payload = envelope != null ? envelope.getPayload() : null;
        if (payload != null && payload.getBizId() != null && !payload.getBizId().isBlank()) {
            return LOCK_KEY_PREFIX + payload.getBizId();
        }
        return LOCK_KEY_PREFIX + "unknown";
    }
}
