package com.infra.demo.presentation.consumer;

import com.infra.demo.application.port.in.CompleteTaskUseCase;
import com.infra.demo.application.port.in.command.CompleteTaskCommand;
import com.infra.demo.domain.task.event.TaskCreatedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * 任務事件 Kafka 消費端驅動配接器 (Task Event Kafka Consumer - Inbound Adapter)
 * <p>
 * <b>【六角架構與 CQRS 架構定位】</b><br>
 * 位於表現層 ({@code presentation/consumer/})，作為驅動端配接器 (Inbound Adapter)。<br>
 * 負責監聽 Kafka 主題 {@code task-events}，消費由 {@code TaskController.createTask} 發布之 {@link TaskCreatedEvent} 領域事件，
 * 並呼叫應用層 CQRS 寫入端用例 ({@link CompleteTaskUseCase}) 完成任務生命週期的「最後一哩路」。
 * </p>
 * <p>
 * <b>【全鏈路追蹤 (Distributed Tracing)】</b><br>
 * 自動自 Kafka 訊息標頭 {@code X-Trace-Id} 提取全鏈路追蹤識別碼並注入當前執行緒之 {@link MDC}，
 * 確保事件驅動架構下跨進程的可觀測性。
 * </p>
 * <p>
 * <b>【死信佇列 (DLQ / DLT) 支援】</b><br>
 * 當消費失敗並達重試上限後，由 {@code KafkaConsumerConfig} 之 {@link org.springframework.kafka.listener.DeadLetterPublishingRecoverer}
 * 自動導流至 {@code task-events.DLT}，並由 {@link #onTaskCreatedDlt(Object, String, String)} 進行安全監控與告警記錄。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Component
public class TaskEventKafkaConsumer {

    private static final Logger log = LoggerFactory.getLogger(TaskEventKafkaConsumer.class);

    private final CompleteTaskUseCase completeTaskUseCase;

    public TaskEventKafkaConsumer(CompleteTaskUseCase completeTaskUseCase) {
        this.completeTaskUseCase = completeTaskUseCase;
    }

    /**
     * 監聽並消費任務建立領域事件
     *
     * @param event        任務建立領域事件載荷
     * @param traceIdBytes 來自 Kafka 標頭之分散式追蹤碼 (X-Trace-Id)
     */
    @KafkaListener(
            topics = "task-events",
            groupId = "${spring.kafka.consumer.group-id:demo-service-group}"
    )
    public void onTaskCreated(@Payload TaskCreatedEvent event,
                              @Header(name = "X-Trace-Id", required = false) byte[] traceIdBytes) {
        String traceId = traceIdBytes != null ? new String(traceIdBytes, StandardCharsets.UTF_8) : null;
        if (traceId != null && !traceId.isBlank()) {
            MDC.put("traceId", traceId);
        }

        try {
            log.info("[Kafka-Consumer] 📥 成功接收到任務建立領域事件: TaskId=[{}], TaskNo=[{}], Title=[{}], TraceId=[{}]",
                    event.getTaskId(), event.getTaskNo(), event.getTitle(), traceId);

            // 呼叫 CQRS Command 寫入模型：推進任務生命週期 (PENDING -> PROCESSING -> COMPLETED)
            CompleteTaskCommand command = new CompleteTaskCommand(event.getTaskId());
            completeTaskUseCase.complete(command);

            log.info("[Kafka-Consumer] ✅ 任務已由 Kafka 非同步消費並完成生命週期狀態流轉！TaskId=[{}]", event.getTaskId());
        } catch (Exception ex) {
            log.error("[Kafka-Consumer] ❌ 處理任務領域事件失敗: TaskId=[{}], 原因: {}",
                    event.getTaskId(), ex.getMessage());
            throw ex;
        } finally {
            MDC.remove("traceId");
        }
    }

    /**
     * 監聽並記錄死信佇列 (DLQ) 訊息
     * <p>
     * 當重試次數耗盡時，訊息由 {@link org.springframework.kafka.listener.DeadLetterPublishingRecoverer}
     * 自動轉發至此死信主題 (task-events.DLT)，避免阻塞正常消費佇列，並記錄告警以供運維追蹤排查。
     * </p>
     *
     * @param payload          死信訊息載荷
     * @param originalTopic    原始主題
     * @param exceptionMessage 失敗異常訊息
     */
    @KafkaListener(
            topics = "task-events.DLT",
            groupId = "${spring.kafka.consumer.group-id:demo-service-group}-dlt"
    )
    public void onTaskCreatedDlt(@Payload Object payload,
                                 @Header(name = "kafka_original-topic", required = false) String originalTopic,
                                 @Header(name = "kafka_exception-message", required = false) String exceptionMessage) {
        log.warn("[Kafka-DLQ] 🚨 接收到死信佇列訊息！原始主題=[{}], 異常原因=[{}], 訊息載荷=[{}]",
                originalTopic, exceptionMessage, payload);
    }
}
