package com.infra.demo.domain.task.aggregate.root;

import com.infra.demo.domain.task.aggregate.vo.TaskId;
import com.infra.demo.domain.task.aggregate.vo.TaskNo;
import com.infra.demo.domain.task.aggregate.vo.TaskStatus;

import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;

/**
 * 任務聚合根 (Task Aggregate Root)
 * <p>
 * <b>【DDD 架構規範約束】</b><br>
 * 1. <b>純 Java (Pure Java)</b>：嚴格零外層依賴，不依賴 Spring、JPA、Jackson 或任何框架註解。<br>
 * 2. <b>嚴禁使用 Lombok</b>：禁止使用 {@code @Data}, {@code @Getter}, {@code @Setter}，確保業務不變性 (Invariants) 受到方法保護。<br>
 * 3. <b>確定性主鍵</b>：在記憶體建立之初，即賦予確定性之 {@link TaskId}（雪花 ID）與 {@link TaskNo}（業務連續號）。<br>
 * 4. <b>聚合自治版本號 (Domain-driven Versioning)</b>：由聚合根自行維護業務版本號 {@code version}，初始為 0，每發生一次業務狀態變更單調遞增 1。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public class Task implements Serializable {

    private final TaskId id;
    private final TaskNo taskNo;
    private String title;
    private String description;
    private TaskStatus status;
    private Integer version;
    private final Instant createdAt;
    private Instant completedAt;

    /**
     * 領域私有建構子：確保只能透過領域行為方法建立聚合根
     */
    private Task(TaskId id, TaskNo taskNo, String title, String description, TaskStatus status, Integer version, Instant createdAt) {
        this.id = Objects.requireNonNull(id, "任務 ID 不得為空");
        this.taskNo = Objects.requireNonNull(taskNo, "任務單號不得為空");
        this.title = validateTitle(title);
        this.description = description != null ? description.trim() : "";
        this.status = Objects.requireNonNull(status, "任務狀態不得為空");
        this.version = version != null ? version : 0;
        this.createdAt = Objects.requireNonNull(createdAt, "建立時間不得為空");
    }

    /**
     * 靜態工廠方法：建立全新任務聚合根 (In-Memory Creation)
     *
     * @param id          由雪花演算法發號器產生之技術主鍵
     * @param taskNo      由資料庫悲觀鎖發號器產生之業務流水號
     * @param title       任務標題
     * @param description 任務描述
     * @return 初始狀態為 PENDING、版本號為 0 之全新任務聚合
     */
    public static Task create(TaskId id, TaskNo taskNo, String title, String description) {
        return new Task(id, taskNo, title, description, TaskStatus.PENDING, 0, Instant.now());
    }

    /**
     * 重新建構工廠方法 (供持久化適配器重組聚合根使用，帶版本號)
     */
    public static Task reconstitute(TaskId id, TaskNo taskNo, String title, String description,
                                   TaskStatus status, Instant createdAt, Instant completedAt, Integer version) {
        Task task = new Task(id, taskNo, title, description, status, version, createdAt);
        task.completedAt = completedAt;
        return task;
    }

    /**
     * 重新建構工廠方法 (向後相容過載方法)
     */
    public static Task reconstitute(TaskId id, TaskNo taskNo, String title, String description,
                                   TaskStatus status, Instant createdAt, Instant completedAt) {
        return reconstitute(id, taskNo, title, description, status, createdAt, completedAt, 0);
    }

    /**
     * 領域行為：標記任務為處理中 (狀態流轉並單調遞增版本號)
     */
    public void markAsProcessing() {
        if (this.status != TaskStatus.PENDING) {
            throw new IllegalStateException("只有處於等待中 (PENDING) 的任務才可轉為處理中，當前狀態: " + this.status);
        }
        this.status = TaskStatus.PROCESSING;
        this.version = (this.version != null ? this.version : 0) + 1;
    }

    /**
     * 領域行為：完成任務 (狀態流轉並單調遞增版本號)
     */
    public void complete() {
        if (this.status == TaskStatus.COMPLETED) {
            throw new IllegalStateException("任務已處於完成狀態，無法重複完成！");
        }
        if (this.status == TaskStatus.CANCELLED) {
            throw new IllegalStateException("已取消的任務無法標記為完成！");
        }
        this.status = TaskStatus.COMPLETED;
        this.completedAt = Instant.now();
        this.version = (this.version != null ? this.version : 0) + 1;
    }

    /**
     * 領域行為：取消任務 (狀態流轉並單調遞增版本號)
     */
    public void cancel() {
        if (this.status == TaskStatus.COMPLETED) {
            throw new IllegalStateException("已完成之任務不允許取消！");
        }
        this.status = TaskStatus.CANCELLED;
        this.version = (this.version != null ? this.version : 0) + 1;
    }

    private String validateTitle(String title) {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("任務標題不得為空！");
        }
        return title.trim();
    }

    // ================= Getter 訪問器 (純 Java，無 Lombok) =================

    public TaskId getId() {
        return id;
    }

    public TaskNo getTaskNo() {
        return taskNo;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public TaskStatus getStatus() {
        return status;
    }

    public Integer getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Task task = (Task) o;
        return Objects.equals(id, task.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
