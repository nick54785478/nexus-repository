package com.infra.demo.presentation.consumer;

import com.blcpgt.sdk.core.constant.TraceConstants;
import com.blcpgt.sdk.kafka.application.contract.EventMessage;
import com.blcpgt.sdk.kafka.iface.BaseEventHandler;
import com.blcpgt.sdk.redis.application.exception.LockAcquisitionException;
import com.blcpgt.sdk.redis.application.port.DistributedLockOperator;
import com.infra.demo.application.port.in.CompleteTaskUseCase;
import com.infra.demo.application.port.in.command.CompleteTaskCommand;
import com.infra.demo.domain.task.event.TaskCreatedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;

/**
 * 任務事件消費端驅動配接器 (Task Event Consumer / EventHandler - Inbound Adapter)
 * <p>
 * <b>【六角架構與零樣板設計】</b><br>
 * 位於表現層 ({@code presentation/consumer/})，直接繼承 {@link BaseEventHandler}{@code <TaskCreatedEvent>}。<br>
 * Kafka 主題監聽（{@code @KafkaListener} + SpEL 動態綁定）、JSON 反序列化為 {@link EventMessage}{@code <TaskCreatedEvent>}、
 * MDC {@code traceId} 還原與清理、冪等擴充預留均由父類自動處理；
 * 本類僅需宣告 {@link #getTopic()} 並專注實作 {@link #handle(EventMessage)} 呼叫應用層 CQRS 用例 ({@link CompleteTaskUseCase})。
 * </p>
 * <p>
 * <b>【Redis 分散式鎖保護 (Watchdog 自動續期)】</b><br>
 * 消費時透過 {@link DistributedLockOperator} 針對單一任務主鍵 ({@code kafka:task-created:<taskId>}) 取得分散式互斥鎖，
 * 防止多實例併發消費或重平衡重複投遞造成同一筆任務狀態流轉競爭；採 Redisson Watchdog 自動續期模式，
 * 並在搶鎖逾時時拋出 {@link LockAcquisitionException} 交由 Spring Kafka 重試與 DLT 機制處理，避免訊息靜默遺失。
 * </p>
 * <p>
 * <b>【死信佇列 (DLQ / DLT) 支援】</b><br>
 * 當消費失敗並達重試上限後，由 {@code KafkaConsumerConfig} 之死信發布恢復器
 * 自動導流至 {@code task-events.DLT}，並由 {@link #onTaskCreatedDlt(String, String, String)} 進行安全監控與告警記錄。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Component
@ConditionalOnProperty(prefix = "blcpgt.redis", name = "enabled", havingValue = "true", matchIfMissing = true)
public class TaskEventKafkaConsumer extends BaseEventHandler<TaskCreatedEvent> {

    private static final Logger log = LoggerFactory.getLogger(TaskEventKafkaConsumer.class);

    /**
     * 任務消費鎖鍵前綴（SDK 會自動補上 {@code <key-prefix>:lock:} 命名空間）
     */
    private static final String LOCK_KEY_PREFIX = "kafka:task-created:";

    /**
     * 搶鎖最長等待時間
     */
    private static final Duration LOCK_WAIT_TIME = Duration.ofSeconds(3);

    private final CompleteTaskUseCase completeTaskUseCase;
    private final DistributedLockOperator distributedLockOperator;
    private final String taskEventsTopic;

    /**
     * 建構任務事件 Kafka 消費端
     *
     * @param completeTaskUseCase     任務完成應用層用例
     * @param objectMapper            Jackson 3 物件對應器（交由父類進行 JSON 反序列化）
     * @param distributedLockOperator Redis 分散式鎖操作介面（Redisson Watchdog 實作）
     * @param taskEventsTopic         監聽之 Kafka 主題名稱
     */
    public TaskEventKafkaConsumer(
            CompleteTaskUseCase completeTaskUseCase,
            ObjectMapper objectMapper,
            DistributedLockOperator distributedLockOperator,
            @Value("${demo.kafka.topics.task-events:task-events}") String taskEventsTopic) {
        super(objectMapper);
        this.completeTaskUseCase = completeTaskUseCase;
        this.distributedLockOperator = distributedLockOperator;
        this.taskEventsTopic = taskEventsTopic;
    }

    /**
     * 宣告本消費端訂閱的 Kafka 主題（來源於 {@code demo.kafka.topics.task-events}，由父類 {@link BaseEventHandler} 透過 SpEL 綁定監聽）
     *
     * @return 目標主題名稱
     */
    @Override
    public String getTopic() {
        return taskEventsTopic;
    }

    /**
     * 核心業務處理實作：先透過 {@link DistributedLockOperator} 鎖定目標任務，再推進任務生命週期 (PENDING -> COMPLETED)
     *
     * @param message 包含事件中繼資料與 {@link TaskCreatedEvent} 載荷的標準事件封裝
     * @throws LockAcquisitionException 當相同任務正由其他節點處理且超過等待時間仍無法取得鎖時拋出
     */
    @Override
    protected void handle(EventMessage<TaskCreatedEvent> message) {
        TaskCreatedEvent event = message.payload();
        String lockKey = buildLockKey(event);
        String traceId = MDC.get(TraceConstants.MDC_TRACE_ID_KEY);

        try {
            distributedLockOperator.executeWithLock(lockKey, LOCK_WAIT_TIME, () -> {
                log.info("[Kafka-Consumer] 📥 成功取得分散式鎖 [{}] 並接收到任務建立事件: EventId=[{}], EventType=[{}], TargetId=[{}], TaskId=[{}], TaskNo=[{}], Title=[{}], OccurredAt=[{}], TraceId=[{}]",
                        lockKey, message.eventId(), message.eventType(), message.targetId(),
                        event.getTaskId(), event.getTaskNo(), event.getTitle(),
                        message.occurredAt(), traceId);

                CompleteTaskCommand command = new CompleteTaskCommand(event.getTaskId());
                completeTaskUseCase.complete(command);

                log.info("[Kafka-Consumer] ✅ 任務已由 Kafka 非同步消費並完成生命週期狀態流轉！LockKey=[{}], EventId=[{}], TaskId=[{}]",
                        lockKey, message.eventId(), event.getTaskId());
            });
        } catch (LockAcquisitionException ex) {
            log.warn("[Kafka-Consumer] 🔒 取得分散式鎖逾時，放棄本次消費並交由 Kafka 重試機制處理: LockKey=[{}], EventId=[{}], TaskId=[{}], TraceId=[{}]",
                    lockKey, message.eventId(), event.getTaskId(), traceId);
            throw ex;
        }
    }

    /**
     * 監聽並記錄死信佇列 (DLQ) 訊息
     *
     * @param payload          死信 JSON 訊息載荷
     * @param originalTopic    原始主題
     * @param exceptionMessage 失敗異常訊息
     */
    @KafkaListener(
            topics = "${demo.kafka.topics.task-events-dlt:task-events.DLT}",
            groupId = "${spring.kafka.consumer.group-id:demo-service-group}-dlt"
    )
    public void onTaskCreatedDlt(@Payload String payload,
                                 @Header(name = "kafka_original-topic", required = false) String originalTopic,
                                 @Header(name = "kafka_exception-message", required = false) String exceptionMessage) {
        log.warn("[Kafka-DLQ] 🚨 接收到死信佇列訊息！原始主題=[{}], 異常原因=[{}], 訊息載荷=[{}]",
                originalTopic, exceptionMessage, payload);
    }

    /**
     * 組裝任務事件專屬之分散式鎖業務鍵名
     *
     * @param event 任務建立領域事件
     * @return 鎖鍵名（例如 {@code kafka:task-created:1001}）
     */
    private String buildLockKey(TaskCreatedEvent event) {
        String target = (event != null && event.getTaskId() != null)
                ? String.valueOf(event.getTaskId())
                : "unknown";
        return LOCK_KEY_PREFIX + target;
    }
}
