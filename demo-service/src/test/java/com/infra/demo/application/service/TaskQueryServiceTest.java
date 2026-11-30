package com.infra.demo.application.service;

import com.infra.demo.application.port.in.query.GetTaskQuery;
import com.infra.demo.application.port.out.TaskQueryRepositoryPort;
import com.infra.demo.application.view.TaskGottenView;
import com.infra.demo.domain.task.exception.TaskNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 任務查詢應用服務 UseCase 業務單元測試 (CQRS Read Side - Direct DB Projection Tests)
 * <p>
 * <b>【測試規範遵循】</b><br>
 * 每個測試方法上方皆依照 AGENTS.md 規範，採用 Gherkin 語法撰寫業務情境描述。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("TaskQueryService UseCase 單元測試 (CQRS Direct DB Projection)")
class TaskQueryServiceTest {

    @Mock
    private TaskQueryRepositoryPort taskQueryRepositoryPort;

    private TaskQueryService taskQueryService;

    @BeforeEach
    void setUp() {
        taskQueryService = new TaskQueryService(taskQueryRepositoryPort);
    }

    /**
     * Feature: 查詢任務業務流程 (CQRS Direct DB Projection)
     * Scenario: 指定之任務存在時成功取得投影視圖 TaskGottenView (包含版本號)
     * Given 資料庫中存在 TaskId 為 1001L 之任務投影視圖
     * When 呼叫 GetTaskUseCase.getById()
     * Then 成功取得該任務投影視圖，且包含版本號 1
     */
    @Test
    @DisplayName("Feature: 查詢任務 - Scenario: 任務存在時成功自 Projection Port 取得 TaskGottenView")
    void testGetTaskByIdSuccess() {
        // Given
        TaskGottenView expectedView = new TaskGottenView(
                1001L,
                "TSK-20261130-000003",
                "已存在之任務",
                "描述內容",
                "COMPLETED",
                1,
                Instant.now(),
                Instant.now()
        );
        when(taskQueryRepositoryPort.findProjectedById(1001L)).thenReturn(Optional.of(expectedView));

        // When
        TaskGottenView view = taskQueryService.getById(new GetTaskQuery(1001L));

        // Then
        assertThat(view).isNotNull();
        assertThat(view.id()).isEqualTo(1001L);
        assertThat(view.taskNo()).isEqualTo("TSK-20261130-000003");
        assertThat(view.title()).isEqualTo("已存在之任務");
        assertThat(view.status()).isEqualTo("COMPLETED");
        assertThat(view.version()).isEqualTo(1);
        verify(taskQueryRepositoryPort).findProjectedById(1001L);
    }

    /**
     * Feature: 查詢任務業務流程 (CQRS Direct DB Projection)
     * Scenario: 指定之任務不存在時拋出 TaskNotFoundException 領域例外
     * Given 資料庫中查無 TaskId 為 9999L 之任務
     * When 呼叫 GetTaskUseCase.getById()
     * Then 應拋出 TaskNotFoundException 且提示找不到該任務
     */
    @Test
    @DisplayName("Feature: 查詢任務 - Scenario: 任務不存在時拋出 TaskNotFoundException")
    void testGetTaskByIdNotFound() {
        // Given
        when(taskQueryRepositoryPort.findProjectedById(9999L)).thenReturn(Optional.empty());

        // When & Then
        assertThatThrownBy(() -> taskQueryService.getById(new GetTaskQuery(9999L)))
                .isInstanceOf(TaskNotFoundException.class)
                .hasMessageContaining("找不到指定之任務實體: TaskId=[9999]");
        verify(taskQueryRepositoryPort).findProjectedById(9999L);
    }
}
