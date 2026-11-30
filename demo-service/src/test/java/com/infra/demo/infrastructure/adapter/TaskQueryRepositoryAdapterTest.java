package com.infra.demo.infrastructure.adapter;

import com.infra.demo.application.view.TaskGottenView;
import com.infra.demo.infrastructure.persistence.task.repository.TaskJpaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 任務查詢適配器單元測試 (Task Query Repository Adapter Tests)
 * <p>
 * <b>【測試規範遵循】</b><br>
 * 每個測試方法上方皆依照 AGENTS.md 規範，採用 Gherkin 語法撰寫業務情境描述。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("TaskQueryRepositoryAdapter 單元測試 (CQRS Direct DB Projection Adapter)")
class TaskQueryRepositoryAdapterTest {

    @Mock
    private TaskJpaRepository jpaRepository;

    private TaskQueryRepositoryAdapter adapter;

    @BeforeEach
    void setUp() {
        adapter = new TaskQueryRepositoryAdapter(jpaRepository);
    }

    /**
     * Feature: 查詢適配器直接資料庫投影 (Direct DB Projection Adapter)
     * Scenario: 依 ID 成功自 JPA 儲存庫取得投影視圖
     * Given JPA 儲存庫存在指定 ID 之投影視圖
     * When 呼叫 findProjectedById(id)
     * Then 成功取得該視圖
     */
    @Test
    @DisplayName("Feature: 查詢適配器 - Scenario: 依 ID 成功取得投影視圖")
    void testFindProjectedById() {
        // Given
        Long id = 12345L;
        TaskGottenView view = new TaskGottenView(id, "TSK-001", "測試任務", "描述", "PENDING", Instant.now(), null);
        when(jpaRepository.findProjectedById(id)).thenReturn(Optional.of(view));

        // When
        Optional<TaskGottenView> result = adapter.findProjectedById(id);

        // Then
        assertThat(result).isPresent();
        assertThat(result.get().id()).isEqualTo(id);
        verify(jpaRepository).findProjectedById(id);
    }

    /**
     * Feature: 查詢適配器直接資料庫投影 (Direct DB Projection Adapter)
     * Scenario: 依業務單號成功自 JPA 儲存庫取得投影視圖
     * Given JPA 儲存庫存在指定 taskNo 之投影視圖
     * When 呼叫 findProjectedByTaskNo(taskNo)
     * Then 成功取得該視圖
     */
    @Test
    @DisplayName("Feature: 查詢適配器 - Scenario: 依業務單號成功取得投影視圖")
    void testFindProjectedByTaskNo() {
        // Given
        String taskNo = "TSK-001";
        TaskGottenView view = new TaskGottenView(12345L, taskNo, "測試任務", "描述", "PENDING", Instant.now(), null);
        when(jpaRepository.findProjectedByTaskNo(taskNo)).thenReturn(Optional.of(view));

        // When
        Optional<TaskGottenView> result = adapter.findProjectedByTaskNo(taskNo);

        // Then
        assertThat(result).isPresent();
        assertThat(result.get().taskNo()).isEqualTo(taskNo);
        verify(jpaRepository).findProjectedByTaskNo(taskNo);
    }
}
