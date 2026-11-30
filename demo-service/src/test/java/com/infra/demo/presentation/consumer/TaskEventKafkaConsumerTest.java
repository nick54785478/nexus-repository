package com.infra.demo.presentation.consumer;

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

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 任務事件 Kafka 消費端單元測試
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

    private TaskEventKafkaConsumer kafkaConsumer;

    @BeforeEach
    void setUp() {
        kafkaConsumer = new TaskEventKafkaConsumer(completeTaskUseCase);
    }

    /**
     * Feature: 任務 Kafka 事件驅動處理 (最後一哩路)
     * Scenario: 成功接收 TaskCreatedEvent 並調用 CompleteTaskUseCase 推進狀態
     * Given 收到來自 Kafka 的 TaskCreatedEvent (TaskId: 1001L, TaskNo: "TSK-001")
     *   And 訊息標頭攜帶分散式追蹤碼 "trace-xyz-123"
     * When 消費端觸發 onTaskCreated()
     * Then 應調用 CompleteTaskUseCase.complete()，且傳入正確的 TaskId
     */
    @Test
    @DisplayName("Feature: Kafka 事件消費 - Scenario: 成功接收 TaskCreatedEvent 並調用 CompleteTaskUseCase")
    void testOnTaskCreatedSuccess() {
        // Given
        TaskCreatedEvent event = new TaskCreatedEvent(1001L, "TSK-001", "測試 Kafka 消費");
        byte[] traceIdBytes = "trace-xyz-123".getBytes(StandardCharsets.UTF_8);

        TaskGottenResult mockResult = new TaskGottenResult(
                1001L, "TSK-001", "測試 Kafka 消費", "描述",
                "COMPLETED", Instant.now(), Instant.now()
        );
        when(completeTaskUseCase.complete(any(CompleteTaskCommand.class))).thenReturn(mockResult);

        // When
        kafkaConsumer.onTaskCreated(event, traceIdBytes);

        // Then
        ArgumentCaptor<CompleteTaskCommand> captor = ArgumentCaptor.forClass(CompleteTaskCommand.class);
        verify(completeTaskUseCase).complete(captor.capture());
        CompleteTaskCommand capturedCommand = captor.getValue();
        assertThat(capturedCommand.taskId()).isEqualTo(1001L);
    }

    /**
     * Feature: Kafka 死信佇列處理 (DLQ)
     * Scenario: 當接收到 task-events.DLT 死信訊息時正常記錄不拋出異常
     * Given 收到重試耗盡轉發至 DLT 之死信訊息
     * When 消費端觸發 onTaskCreatedDlt()
     * Then 應安全捕獲並完成日誌記錄，不拋出任何異常
     */
    @Test
    @DisplayName("Feature: Kafka 死信處理 - Scenario: 成功監聽並記錄 DLQ 死信訊息")
    void testOnTaskCreatedDlt() {
        // Given
        Object payload = "{\"taskId\":385403844634460160}";
        String originalTopic = "task-events";
        String exceptionMessage = "找不到指定之任務實體: TaskId=[385403844634460160]";

        // When & Then
        assertDoesNotThrow(() -> kafkaConsumer.onTaskCreatedDlt(payload, originalTopic, exceptionMessage));
    }
}
