package com.infra.demo.domain.task.event;

import com.blcpgt.sdk.core.model.BaseEvent;

import java.io.Serial;

/**
 * 任務建立領域事件 (Task Created Domain Event)
 * <p>
 * <b>【命名與設計規範】</b><br>
 * 遵循 AGENTS.md 規範：{@code N + Ved + Event}。<br>
 * 實作 {@link BaseEvent} 純標記介面，僅保留純粹領域業務欄位（{@code taskId}、{@code taskNo}、{@code title}）；
 * 技術性中繼資料（{@code eventId}、{@code eventType}、{@code targetId}、{@code occurredAt}、{@code traceId}）
 * 統一交由 {@code KafkaMessagePublisher} 於發布時生成並聚合為 {@code EventMessage} 後轉為 JSON 投遞。<br>
 * 保持 100% 純 Java，不依賴任何外部框架、Lombok 與 Jackson 註解。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public class TaskCreatedEvent implements BaseEvent {

    @Serial
    private static final long serialVersionUID = 1L;

    private final Long taskId;
    private final String taskNo;
    private final String title;

    /**
     * 建立任務領域事件實例
     *
     * @param taskId 任務雪花主鍵 ID
     * @param taskNo 任務業務連續單號
     * @param title  任務標題
     */
    public TaskCreatedEvent(Long taskId, String taskNo, String title) {
        this.taskId = taskId;
        this.taskNo = taskNo;
        this.title = title;
    }

    public Long getTaskId() {
        return taskId;
    }

    public String getTaskNo() {
        return taskNo;
    }

    public String getTitle() {
        return title;
    }

    @Override
    public String toString() {
        return "TaskCreatedEvent{" +
                "taskId=" + taskId +
                ", taskNo='" + taskNo + '\'' +
                ", title='" + title + '\'' +
                '}';
    }
}
