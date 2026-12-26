package com.infra.rabbitmq.presentation.consumer;

import com.blcpgt.sdk.core.constant.TraceConstants;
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
 * RabbitMQ 純業務事件延遲範例消費端 (繼承 SDK {@link BaseEventListener} 零樣板實作)
 * <p>
 * 僅需覆寫 {@link #getQueue()} 與 {@link #handle(DelaySampleTriggeredEvent)}，
 * 即可由父類自動完成監聽器註冊、Jackson 3 反序列化與 MDC {@code traceId} 還原／清理。
 * </p>
 * <p>
 * <b>【Redis 分散式鎖保護 (Watchdog 自動續期)】</b><br>
 * 消費時透過 {@link DistributedLockOperator} 依業務單號 ({@code rabbit:delay-sample:<bizId>}) 取得互斥鎖，
 * 防止多實例併發消費同一筆延遲事件造成狀態錯亂。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Component
@ConditionalOnProperty(prefix = "blcpgt.redis", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RabbitDelaySampleConsumer extends BaseEventListener<DelaySampleTriggeredEvent> {

    private static final Logger log = LoggerFactory.getLogger(RabbitDelaySampleConsumer.class);

    /**
     * 延遲範例消費鎖鍵前綴（SDK 會自動補上 {@code <key-prefix>:lock:} 命名空間）
     */
    private static final String LOCK_KEY_PREFIX = "rabbit:delay-sample:";

    /**
     * 搶鎖最長等待時間
     */
    private static final Duration LOCK_WAIT_TIME = Duration.ofSeconds(3);

    private final DistributedLockOperator distributedLockOperator;

    /**
     * 建構 RabbitMQ 純業務事件延遲範例消費端
     *
     * @param objectMapper            Jackson 3 物件對應器（交由父類進行 JSON 反序列化）
     * @param distributedLockOperator Redis 分散式鎖操作介面（Redisson Watchdog 實作）
     */
    public RabbitDelaySampleConsumer(ObjectMapper objectMapper, DistributedLockOperator distributedLockOperator) {
        super(objectMapper);
        this.distributedLockOperator = distributedLockOperator;
    }

    /**
     * 宣告本消費端監聽之 RabbitMQ 工作佇列名稱
     *
     * @return 工作佇列名稱
     */
    @Override
    public String getQueue() {
        return RabbitSampleTopologyConfig.SAMPLE_DELAY_WORK_QUEUE;
    }

    /**
     * 處理反序列化完成之延遲到期事件（以 Redis 分散式鎖保護單一業務單號執行）
     *
     * @param event 延遲觸發業務事件
     * @throws LockAcquisitionException 超過等待時間仍無法取得鎖時拋出
     */
    @Override
    protected void handle(DelaySampleTriggeredEvent event) {
        String lockKey = buildLockKey(event);
        String traceId = MDC.get(TraceConstants.MDC_TRACE_ID_KEY);

        try {
            distributedLockOperator.executeWithLock(lockKey, LOCK_WAIT_TIME, () ->
                    log.info("[RabbitSampleConsumer] ⏰ 成功取得分散式鎖 [{}] 並接收到 BaseEvent 延遲到期事件！BizId=[{}], Content=[{}], Delay=[{}s], TraceId=[{}]",
                            lockKey,
                            event.getBizId(),
                            event.getContent(),
                            event.getDelaySeconds(),
                            traceId)
            );
        } catch (LockAcquisitionException ex) {
            log.warn("[RabbitSampleConsumer] 🔒 取得分散式鎖逾時，略過本次消費並交由容器錯誤處理: LockKey=[{}], BizId=[{}], TraceId=[{}]",
                    lockKey, event.getBizId(), traceId);
            throw ex;
        }
    }

    /**
     * 依延遲事件之業務識別碼組裝分散式鎖鍵名
     *
     * @param event 延遲觸發業務事件
     * @return 鎖鍵名（例如 {@code rabbit:delay-sample:ORD-SAMPLE-001}）
     */
    private String buildLockKey(DelaySampleTriggeredEvent event) {
        String target = (event != null && event.getBizId() != null && !event.getBizId().isBlank())
                ? event.getBizId()
                : "unknown";
        return LOCK_KEY_PREFIX + target;
    }
}
