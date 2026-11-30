package com.infra.demo.domain.task.event;

import com.infra.common.model.BaseEvent;

/**
 * 任務建立領域事件 (Task Created Domain Event)
 * <p>
 * <b>【命名與設計規範】</b><br>
 * 遵循 AGENTS.md 規範：{@code N + Ved + Event}。<br>
 * 繼承 {@link BaseEvent}，以 {@code taskNo} 作為 Kafka 分區鍵。<br>
 * 保持純 Java，不依賴任何外部框架與 Jackson 註解。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public class TaskCreatedEvent extends BaseEvent {

    private static final long serialVersionUID = 1L;

    private final Long taskId;
    private final String taskNo;
    private final String title;

    /**
     * 無參建構子 (供框架底層反序列化使用，保持純 Java)
     */
    protected TaskCreatedEvent() {
        super(null);
        this.taskId = null;
        this.taskNo = null;
        this.title = null;
    }

    public TaskCreatedEvent(Long taskId, String taskNo, String title) {
        super(taskNo); // 以 taskNo 作為 Kafka 分區路由目標 ID (targetId)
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
                "eventId='" + getEventId() + '\'' +
                ", taskId=" + taskId +
                ", taskNo='" + taskNo + '\'' +
                ", title='" + title + '\'' +
                ", occurredAt=" + getOccurredAt() +
                '}';
    }
}
