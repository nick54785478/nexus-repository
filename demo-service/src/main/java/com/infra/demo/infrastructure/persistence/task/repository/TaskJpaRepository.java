package com.infra.demo.infrastructure.persistence.task.repository;

import com.infra.demo.application.view.TaskGottenView;
import com.infra.demo.infrastructure.persistence.task.entity.TaskJpaEntity;
import com.blcpgt.sdk.jpa.infra.persistence.repository.BaseRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * 任務 Spring Data JPA 儲存庫
 * <p>
 * 繼承中台 {@link BaseRepository}，原生享有 JpaRepository 與 JpaSpecificationExecutor 之進階動態查詢能力。<br>
 * 同時支援 CQRS 讀取端 Direct DB Constructor Projection，直接投影至 {@link TaskGottenView}，包含版本號 {@code version}。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Repository
public interface TaskJpaRepository extends BaseRepository<TaskJpaEntity, Long> {

    /**
     * 依據業務單號查詢 JPA 實體 (寫入端/領域聚合內部使用)
     *
     * @param taskNo 任務流水號
     * @return TaskJpaEntity
     */
    Optional<TaskJpaEntity> findByTaskNo(String taskNo);

    /**
     * CQRS Direct DB Projection：依主鍵 ID 直接建構查詢投影視圖 (包含 version 版本號)
     *
     * @param id 任務主鍵 ID
     * @return 任務投影視圖
     */
    @Query("""
        SELECT new com.infra.demo.application.view.TaskGottenView(
            t.id,
            t.taskNo,
            t.title,
            t.description,
            t.status,
            t.version,
            t.createdAt,
            t.completedAt
        )
        FROM TaskJpaEntity t
        WHERE t.id = :id
    """)
    Optional<TaskGottenView> findProjectedById(@Param("id") Long id);

    /**
     * CQRS Direct DB Projection：依業務單號直接建構查詢投影視圖 (包含 version 版本號)
     *
     * @param taskNo 任務流水號
     * @return 任務投影視圖
     */
    @Query("""
        SELECT new com.infra.demo.application.view.TaskGottenView(
            t.id,
            t.taskNo,
            t.title,
            t.description,
            t.status,
            t.version,
            t.createdAt,
            t.completedAt
        )
        FROM TaskJpaEntity t
        WHERE t.taskNo = :taskNo
    """)
    Optional<TaskGottenView> findProjectedByTaskNo(@Param("taskNo") String taskNo);
}
