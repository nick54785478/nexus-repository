package com.infra.demo.presentation.consumer;

import com.blcpgt.sdk.core.constant.TraceConstants;
import com.blcpgt.sdk.kafka.application.contract.EventMessage;
import com.blcpgt.sdk.redis.application.exception.LockAcquisitionException;
import com.blcpgt.sdk.redis.application.port.DistributedLockOperator;
import com.infra.demo.application.dto.TaskGottenResult;
import com.infra.demo.application.port.in.CompleteTaskUseCase;
import com.infra.demo.application.port.in.command.CompleteTaskCommand;
import com.infra.demo.domain.task.event.TaskCreatedEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 任務事件 Kafka 消費端 (EventHandler) 單元測試
 * <p>
 * <b>【測試規範遵循】</b><br>
 * 遵循 AGENTS.md 規範：使用 Gherkin 語法撰寫業務情境描述。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("TaskEventKafkaConsumer 消費端單元測試")
class TaskEventKafkaConsumerTest {

    @Mock
    private CompleteTaskUseCase completeTaskUseCase;

    @Mock
    private DistributedLockOperator distributedLockOperator;

    private ObjectMapper objectMapper;
    private TaskEventKafkaConsumer kafkaConsumer;

    @BeforeEach
    void setUp() {
        objectMapper = JsonMapper.builder().build();
        kafkaConsumer = new TaskEventKafkaConsumer(completeTaskUseCase, objectMapper, distributedLockOperator, "task-events");
    }

    /**
     * Feature: 任務 Kafka 事件驅動處理 (分散式鎖保護 + JSON 反序列化 + 狀態流轉)
     * Scenario: 成功取得 Redis 分散式鎖並反序列化 JSON 封裝後調用 CompleteTaskUseCase 推進狀態
     * Given 由 EventMessage 聚合 TaskCreatedEvent (TaskId: 1001L, TaskNo: "TSK-001") 並透過 Jackson 轉為 JSON 字串
     *   And DistributedLockOperator 正常取得鎖 "kafka:task-created:1001" 並執行鎖內業務邏輯
     *   And 訊息標頭攜帶分散式追蹤碼 "trace-xyz-123"
     * When 消費端觸發父類內建監聽入口 onMessage()
     * Then 應以正確鎖鍵與等待時間呼叫 DistributedLockOperator，並調用 CompleteTaskUseCase.complete() 傳入 TaskId=1001L，結束後清理 MDC
     */
    @Test
    @DisplayName("Feature: Kafka 事件消費 - Scenario: 取得分散式鎖並透過父類 onMessage 調用 CompleteTaskUseCase")
    void testOnTaskCreatedSuccess() {
        // Given
        assertThat(kafkaConsumer.getTopic()).isEqualTo("task-events");
        TaskCreatedEvent event = new TaskCreatedEvent(1001L, "TSK-001", "測試 Kafka 消費");
        EventMessage<TaskCreatedEvent> envelope = EventMessage.of("TSK-001", "trace-xyz-123", event);
        String rawJson = objectMapper.writeValueAsString(envelope);
        byte[] traceIdBytes = "trace-xyz-123".getBytes(StandardCharsets.UTF_8);

        doAnswer(invocation -> {
            Runnable action = invocation.getArgument(2);
            action.run();
            return null;
        }).when(distributedLockOperator).executeWithLock(anyString(), any(Duration.class), any(Runnable.class));

        TaskGottenResult mockResult = new TaskGottenResult(
                1001L, "TSK-001", "測試 Kafka 消費", "描述",
                "COMPLETED", Instant.now(), Instant.now()
        );
        when(completeTaskUseCase.complete(any(CompleteTaskCommand.class))).thenReturn(mockResult);

        // When
        kafkaConsumer.onMessage(rawJson, traceIdBytes);

        // Then
        verify(distributedLockOperator).executeWithLock(
                eq("kafka:task-created:1001"),
                eq(Duration.ofSeconds(3)),
                any(Runnable.class)
        );
        ArgumentCaptor<CompleteTaskCommand> captor = ArgumentCaptor.forClass(CompleteTaskCommand.class);
        verify(completeTaskUseCase).complete(captor.capture());
        assertThat(captor.getValue().taskId()).isEqualTo(1001L);
        assertThat(MDC.get(TraceConstants.MDC_TRACE_ID_KEY)).isNull();
    }

    /**
     * Feature: 任務 Kafka 事件併發搶鎖防重
     * Scenario: 相同任務正由其他節點處理導致搶鎖逾時時，不應執行業務用例且應拋出 LockAcquisitionException 觸發重試
     * Given DistributedLockOperator 針對鎖鍵 "kafka:task-created:1001" 拋出 LockAcquisitionException
     * When 消費端收到同一筆 TaskCreatedEvent 並執行 onMessage()
     * Then 應向上拋出 LockAcquisitionException、不呼叫 CompleteTaskUseCase，且 MDC 不殘留 traceId
     */
    @Test
    @DisplayName("Feature: Kafka 事件併發防重 - Scenario: 搶鎖逾時拋出 LockAcquisitionException 並阻斷重複執行")
    void testOnTaskCreatedLockAcquisitionTimeout() {
        // Given
        TaskCreatedEvent event = new TaskCreatedEvent(1001L, "TSK-001", "併發鎖測試");
        EventMessage<TaskCreatedEvent> envelope = EventMessage.of("TSK-001", "trace-lock-fail", event);
        String rawJson = objectMapper.writeValueAsString(envelope);
        byte[] traceIdBytes = "trace-lock-fail".getBytes(StandardCharsets.UTF_8);

        doThrow(new LockAcquisitionException("kafka:task-created:1001", "取得分散式鎖逾時"))
                .when(distributedLockOperator).executeWithLock(eq("kafka:task-created:1001"), eq(Duration.ofSeconds(3)), any(Runnable.class));

        // When & Then
        assertThatThrownBy(() -> kafkaConsumer.onMessage(rawJson, traceIdBytes))
                .isInstanceOf(LockAcquisitionException.class);
        verify(completeTaskUseCase, never()).complete(any(CompleteTaskCommand.class));
        assertThat(MDC.get(TraceConstants.MDC_TRACE_ID_KEY)).isNull();
    }

    /**
     * Feature: Kafka 死信佇列處理 (DLQ)
     * Scenario: 當接收到 task-events.DLT 死信訊息時正常記錄不拋出異常
     * Given 收到重試耗盡轉發至 DLT 之死信 JSON 訊息
     * When 消費端觸發 onTaskCreatedDlt()
     * Then 應安全捕獲並完成日誌記錄，不拋出任何異常
     */
    @Test
    @DisplayName("Feature: Kafka 死信處理 - Scenario: 成功監聽並記錄 DLQ 死信訊息")
    void testOnTaskCreatedDlt() {
        // Given
        String payload = "{\"eventId\":\"evt-1\",\"payload\":{\"taskId\":385403844634460160}}";
        String originalTopic = "task-events";
        String exceptionMessage = "找不到指定之任務實體: TaskId=[385403844634460160]";

        // When & Then
        assertDoesNotThrow(() -> kafkaConsumer.onTaskCreatedDlt(payload, originalTopic, exceptionMessage));
    }
}
