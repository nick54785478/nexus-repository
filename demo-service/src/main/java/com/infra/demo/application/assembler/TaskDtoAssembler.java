package com.infra.demo.application.assembler;

import com.infra.demo.application.dto.TaskGottenResult;
import com.infra.demo.application.view.TaskGottenView;
import com.infra.demo.domain.task.aggregate.root.Task;
import org.springframework.stereotype.Component;

/**
 * 任務 DTO 與視圖組裝器 (Task DTO & View Assembler)
 * <p>
 * <b>【架構定位】</b><br>
 * 遵循 AGENTS.md 規範：負責領域模型 (Task Aggregate) 與應用層傳輸物件 (TaskGottenResult)
 * 及 CQRS 查詢投影視圖 (TaskGottenView) 之間的轉換，保證 DTO 與 View 純粹性，包含版本號 {@code version} 的同步。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Component
public class TaskDtoAssembler {

    /**
     * 聚合根轉換為 Command 端結果傳輸物件
     *
     * @param task 任務聚合根
     * @return 任務結果 DTO
     */
    public TaskGottenResult toResult(Task task) {
        if (task == null) {
            return null;
        }
        return new TaskGottenResult(
                task.getId().getValue(),
                task.getTaskNo().getValue(),
                task.getTitle(),
                task.getDescription(),
                task.getStatus().name(),
                task.getVersion() != null ? task.getVersion() : 0,
                task.getCreatedAt(),
                task.getCompletedAt()
        );
    }

    /**
     * 聚合根轉換為 Query 端投影視圖
     *
     * @param task 任務聚合根
     * @return 任務投影視圖 (TaskGottenView)
     */
    public TaskGottenView toView(Task task) {
        if (task == null) {
            return null;
        }
        return new TaskGottenView(
                task.getId().getValue(),
                task.getTaskNo().getValue(),
                task.getTitle(),
                task.getDescription(),
                task.getStatus().name(),
                task.getVersion() != null ? task.getVersion() : 0,
                task.getCreatedAt(),
                task.getCompletedAt()
        );
    }
}
