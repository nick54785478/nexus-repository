package com.infra.demo.infrastructure.adapter;

import com.infra.demo.application.port.out.TaskRepositoryPort;
import com.infra.demo.domain.task.aggregate.root.Task;
import com.infra.demo.domain.task.aggregate.vo.TaskId;
import com.infra.demo.domain.task.aggregate.vo.TaskNo;
import com.infra.demo.domain.task.aggregate.vo.TaskStatus;
import com.infra.demo.infrastructure.persistence.task.entity.TaskJpaEntity;
import com.infra.demo.infrastructure.persistence.task.repository.TaskJpaRepository;
import org.springframework.stereotype.Component;

import java.time.ZoneId;
import java.util.Optional;

/**
 * 任務持久化儲存庫 Outbound Adapter 適配器
 * <p>
 * <b>【架構定位】</b><br>
 * 遵循 AGENTS.md 規範：Outbound Adapter 一律以 {@code Adapter} 結尾，放置於 {@code infrastructure/adapter/}。<br>
 * 作為防腐層 (ACL)，負責將領域聚合根與 JPA 實體進行相互轉換，隔絕底層資料庫 ORM 對領域模型的侵入。<br>
 * 同時負責領域版本號與資料庫版本號欄位之雙向映射，確保版本號完整傳遞。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Component
public class TaskRepositoryAdapter implements TaskRepositoryPort {

    private final TaskJpaRepository jpaRepository;

    public TaskRepositoryAdapter(TaskJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public Task save(Task task) {
        TaskJpaEntity entity = toEntity(task);
        TaskJpaEntity saved = jpaRepository.save(entity);
        return toDomain(saved);
    }

    @Override
    public Optional<Task> findById(TaskId id) {
        return jpaRepository.findById(id.getValue()).map(this::toDomain);
    }

    @Override
    public Optional<Task> findByTaskNo(TaskNo taskNo) {
        return jpaRepository.findByTaskNo(taskNo.getValue()).map(this::toDomain);
    }

    private TaskJpaEntity toEntity(Task domain) {
        return new TaskJpaEntity(
                domain.getId().getValue(),
                domain.getTaskNo().getValue(),
                domain.getTitle(),
                domain.getDescription(),
                domain.getStatus().name(),
                domain.getCompletedAt(),
                domain.getVersion() != null ? domain.getVersion() : 0
        );
    }

    private Task toDomain(TaskJpaEntity entity) {
        return Task.reconstitute(
                TaskId.of(entity.getId()),
                TaskNo.of(entity.getTaskNo()),
                entity.getTitle(),
                entity.getDescription(),
                TaskStatus.valueOf(entity.getStatus()),
                entity.getCreatedAt() != null ? entity.getCreatedAt().atZone(ZoneId.systemDefault()).toInstant() : java.time.Instant.now(),
                entity.getCompletedAt(),
                entity.getVersion() != null ? entity.getVersion() : 0
        );
    }
}
