package com.infra.demo.infrastructure.persistence.task.entity;

import com.blcpgt.sdk.jpa.infra.persistence.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * 任務 JPA ORM 實體
 * <p>
 * <b>【架構定位】</b><br>
 * 位於 {@code infrastructure/persistence/task/entity/}。<br>
 * 繼承中台 {@link BaseEntity}，自動獲得 {@code createdAt}, {@code updatedAt}, {@code createdBy}, {@code updatedBy}, {@code version} 等欄位。<br>
 * <b>【版本號生命週期管理】</b><br>
 * 遵循領域驅動設計：版本號以聚合根 {@link com.infra.demo.domain.task.aggregate.root.Task} 為單一真理來源，
 * 本實體之 {@link PrePersist} 與 {@link PreUpdate} 作為防禦性兜底，保證資料庫中 {@code version} 欄位永不為 {@code null}，
 * 避免持久化層重疊遞增版本號。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "demo_task")
public class TaskJpaEntity extends BaseEntity {

    @Column(name = "task_no", nullable = false, unique = true, length = 64)
    private String taskNo;

    @Column(name = "title", nullable = false, length = 128)
    private String title;

    @Column(name = "description", length = 512)
    private String description;

    @Column(name = "status", nullable = false, length = 32)
    private String status;

    @Column(name = "completed_at")
    private Instant completedAt;

    public TaskJpaEntity(Long id, String taskNo, String title, String description, String status, Instant completedAt) {
        this(id, taskNo, title, description, status, completedAt, 0);
    }

    public TaskJpaEntity(Long id, String taskNo, String title, String description, String status, Instant completedAt, Integer version) {
        this.setId(id);
        this.taskNo = taskNo;
        this.title = title;
        this.description = description;
        this.status = status;
        this.completedAt = completedAt;
        this.setVersion(version != null ? version : 0);
    }

    @PrePersist
    public void prePersist() {
        if (this.getVersion() == null) {
            this.setVersion(0);
        }
    }

    @PreUpdate
    public void preUpdate() {
        if (this.getVersion() == null) {
            this.setVersion(1);
        }
    }
}
