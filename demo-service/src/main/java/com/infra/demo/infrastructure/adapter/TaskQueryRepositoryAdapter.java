package com.infra.demo.infrastructure.adapter;

import com.infra.demo.application.port.out.TaskQueryRepositoryPort;
import com.infra.demo.application.view.TaskGottenView;
import com.infra.demo.infrastructure.persistence.task.repository.TaskJpaRepository;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * 任務查詢持久化 Outbound Adapter 適配器
 * <p>
 * <b>【架構定位】</b><br>
 * 遵循 AGENTS.md 規範：Outbound Adapter 一律以 {@code Adapter} 結尾，放置於 {@code infrastructure/adapter/}。<br>
 * 專為 CQRS 讀取端服務，透過 {@link TaskJpaRepository} 之 Direct DB Projection 功能，
 * 直接將資料庫紀錄映射為唯讀視圖 {@link TaskGottenView}，不經過領域模型聚合根與 Assembler 轉換。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Component
public class TaskQueryRepositoryAdapter implements TaskQueryRepositoryPort {

    private final TaskJpaRepository jpaRepository;

    public TaskQueryRepositoryAdapter(TaskJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public Optional<TaskGottenView> findProjectedById(Long id) {
        return jpaRepository.findProjectedById(id);
    }

    @Override
    public Optional<TaskGottenView> findProjectedByTaskNo(String taskNo) {
        return jpaRepository.findProjectedByTaskNo(taskNo);
    }
}
