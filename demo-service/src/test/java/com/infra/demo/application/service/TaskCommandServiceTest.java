package com.infra.demo.application.service;

import com.blcpgt.sdk.id.application.port.IdGenerator;
import com.blcpgt.sdk.id.application.port.SequenceGenerator;
import com.blcpgt.sdk.kafka.application.port.KafkaMessagePublisher;
import com.infra.demo.application.assembler.TaskDtoAssembler;
import com.infra.demo.application.dto.TaskGottenResult;
import com.infra.demo.application.port.in.command.CompleteTaskCommand;
import com.infra.demo.application.port.in.command.CreateTaskCommand;
import com.infra.demo.application.port.out.TaskRepositoryPort;
import com.infra.demo.domain.task.aggregate.root.Task;
import com.infra.demo.domain.task.aggregate.vo.TaskId;
import com.infra.demo.domain.task.aggregate.vo.TaskNo;
import com.infra.demo.domain.task.aggregate.vo.TaskStatus;
import com.infra.demo.domain.task.event.TaskCreatedEvent;
import com.infra.demo.domain.task.exception.TaskNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 任務命令應用服務 UseCase 業務單元測試 (CQRS Write Side Tests)
 * <p>
 * <b>【測試規範遵循】</b><br>
 * 每個測試方法上方皆依照 AGENTS.md 規範，採用 Gherkin 語法撰寫業務情境描述。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("TaskCommandService UseCase 單元測試 (CQRS Command Side)")
class TaskCommandServiceTest {

    @Mock
    private IdGenerator idGeneratorPort;

    @Mock
    private SequenceGenerator sequenceGeneratorPort;

    @Mock
    private TaskRepositoryPort taskRepositoryPort;

    @Mock
    private KafkaMessagePublisher kafkaMessagePublisher;

    private final TaskDtoAssembler dtoAssembler = new TaskDtoAssembler();

    private TaskCommandService taskCommandService;

    @BeforeEach
    void setUp() {
        taskCommandService = new TaskCommandService(
                idGeneratorPort,
                sequenceGeneratorPort,
                taskRepositoryPort,
                kafkaMessagePublisher,
                dtoAssembler,
                "task-events"
        );
    }

    /**
     * Feature: 建立任務業務流程 (CQRS Command)
     * Scenario: 成功建立任務並驗證雪花 ID、DB 流水號與 Kafka 領域事件廣播
     * Given 使用者傳入合法標題 "驗證 Nexus 私庫" 與描述
     *   And 雪花演算法發號器產出 1795874553370L
     *   And 資料庫取號鎖產出 "TSK-20261130-000001"
     *   And 儲存庫成功保存任務實體
     * When 呼叫 CreateTaskUseCase.create()
     * Then 回傳的任務結果 DTO 應包含正確的 ID、單號、版本號 0 與 PENDING 狀態
     *   And 應發布 TaskCreatedEvent 領域事件至 Kafka 的 "task-events" 主題
     */
    @Test
    @DisplayName("Feature: 建立任務 - Scenario: 成功建立任務並發布領域事件")
    void testCreateTaskSuccess() {
        // Given
        CreateTaskCommand command = new CreateTaskCommand("驗證 Nexus 私庫", "測試各 starter 切片整合");
        when(idGeneratorPort.nextId()).thenReturn(1795874553370L);
        when(sequenceGeneratorPort.nextCode("TASK", "TSK", 6)).thenReturn("TSK-20261130-000001");
        when(taskRepositoryPort.save(any(Task.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // When
        TaskGottenResult result = taskCommandService.create(command);

        // Then
        assertThat(result).isNotNull();
        assertThat(result.id()).isEqualTo(1795874553370L);
        assertThat(result.taskNo()).isEqualTo("TSK-20261130-000001");
        assertThat(result.title()).isEqualTo("驗證 Nexus 私庫");
        assertThat(result.status()).isEqualTo(TaskStatus.PENDING.name());
        assertThat(result.version()).isEqualTo(0);

        // 驗證領域事件發布 (傳入 taskNo 作為 targetId / 分區鍵，純業務事件實作 BaseEvent)
        ArgumentCaptor<TaskCreatedEvent> eventCaptor = ArgumentCaptor.forClass(TaskCreatedEvent.class);
        verify(kafkaMessagePublisher).publish(eq("task-events"), eq("TSK-20261130-000001"), eventCaptor.capture());
        TaskCreatedEvent capturedEvent = eventCaptor.getValue();
        assertThat(capturedEvent.getTaskId()).isEqualTo(1795874553370L);
        assertThat(capturedEvent.getTaskNo()).isEqualTo("TSK-20261130-000001");
    }

    /**
     * Feature: 完成任務業務流程 (CQRS Command / Kafka Consumer 驅動)
     * Scenario: 任務存在時成功將狀態推進至 COMPLETED 且版本號遞增為 1
     * Given 資料庫中存在 TaskId 為 2001L 且狀態為 PENDING 之任務 (初始版本號 0)
     * When 呼叫 CompleteTaskUseCase.complete()
     * Then 任務狀態應轉變為 COMPLETED、版本號應遞增至 1 且完成時間不為空
     */
    @Test
    @DisplayName("Feature: 完成任務 - Scenario: 成功推進任務狀態至 COMPLETED 且遞增版本號")
    void testCompleteTaskSuccess() {
        // Given
        TaskId taskId = TaskId.of(2001L);
        TaskNo taskNo = TaskNo.of("TSK-20261130-000002");
        Task task = Task.create(taskId, taskNo, "非同步處理任務", "由 Kafka 消費端驅動");
        when(taskRepositoryPort.findById(taskId)).thenReturn(Optional.of(task));
        when(taskRepositoryPort.save(any(Task.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // When
        TaskGottenResult result = taskCommandService.complete(new CompleteTaskCommand(2001L));

        // Then
        assertThat(result).isNotNull();
        assertThat(result.id()).isEqualTo(2001L);
        assertThat(result.status()).isEqualTo(TaskStatus.COMPLETED.name());
        assertThat(result.completedAt()).isNotNull();
        assertThat(result.version()).isEqualTo(1);
        verify(taskRepositoryPort).save(any(Task.class));
    }

    /**
     * Feature: 完成任務業務流程 (CQRS Command)
     * Scenario: 目標任務不存在時拋出 TaskNotFoundException
     * Given 資料庫查無 TaskId 為 8888L 之任務
     * When 呼叫 CompleteTaskUseCase.complete()
     * Then 應拋出 TaskNotFoundException
     */
    @Test
    @DisplayName("Feature: 完成任務 - Scenario: 目標任務不存在拋出例外")
    void testCompleteTaskNotFound() {
        // Given
        when(taskRepositoryPort.findById(TaskId.of(8888L))).thenReturn(Optional.empty());

        // When & Then
        assertThatThrownBy(() -> taskCommandService.complete(new CompleteTaskCommand(8888L)))
                .isInstanceOf(TaskNotFoundException.class)
                .hasMessageContaining("找不到指定之任務實體: TaskId=[8888]");
    }
}
