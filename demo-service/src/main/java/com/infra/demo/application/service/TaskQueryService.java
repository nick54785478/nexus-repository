package com.infra.demo.application.service;

import com.infra.demo.application.port.in.GetTaskUseCase;
import com.infra.demo.application.port.in.query.GetTaskQuery;
import com.infra.demo.application.port.out.TaskQueryRepositoryPort;
import com.infra.demo.application.view.TaskGottenView;
import com.infra.demo.domain.task.exception.TaskNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 任務查詢應用服務 (Task Query Service - CQRS Read Side)
 * <p>
 * <b>【CQRS 與六角架構定位】</b><br>
 * 遵循 AGENTS.md 規範 3-9：Inbound Adapter 於 CQRS 架構下命名為 {@code ... + QueryService}。<br>
 * 專門負責讀取端 (Query Side) 的資料查詢，採唯讀事務 (readOnly = true)。<br>
 * <b>【Direct DB Projection】</b><br>
 * 直接委由 {@link TaskQueryRepositoryPort} 自資料庫層執行直接投影，
 * 完全繞過重型領域聚合根 (Aggregate Root) 的載入與防腐轉換開銷，回傳專屬投影視圖 {@link TaskGottenView}。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Service
public class TaskQueryService implements GetTaskUseCase {

    private final TaskQueryRepositoryPort taskQueryRepositoryPort;

    public TaskQueryService(TaskQueryRepositoryPort taskQueryRepositoryPort) {
        this.taskQueryRepositoryPort = taskQueryRepositoryPort;
    }

    /**
     * 依任務主鍵 ID 查詢任務投影視圖 (Direct DB Projection)
     *
     * @param query 查詢任務參數物件
     * @return 任務投影視圖 (TaskGottenView)
     * @throws TaskNotFoundException 當指定 ID 之任務不存在時拋出
     */
    @Override
    @Transactional(readOnly = true)
    public TaskGottenView getById(GetTaskQuery query) {
        return taskQueryRepositoryPort.findProjectedById(query.taskId())
                .orElseThrow(() -> new TaskNotFoundException(query.taskId()));
    }
}
