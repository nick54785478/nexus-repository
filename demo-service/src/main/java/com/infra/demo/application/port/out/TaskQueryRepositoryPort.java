package com.infra.demo.application.port.out;

import com.infra.demo.application.view.TaskGottenView;

import java.util.Optional;

/**
 * 任務查詢輸出埠 (Task Query Repository Port - CQRS Outbound Port)
 * <p>
 * <b>【CQRS 架構與六角形架構規範】</b><br>
 * 遵循 AGENTS.md 規範 3-8：Outbound Port 一律以 {@code ... + Port} 結尾。<br>
 * 專供 CQRS 讀取端 (Query Side) 進行 Direct DB Projection，直接自底層持久化獲取投影視圖 {@link TaskGottenView}，
 * 繞過領域聚合根 (Aggregate Root) 與防腐轉換，達成純讀取路徑效能極大化。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public interface TaskQueryRepositoryPort {

    /**
     * 依主鍵 ID 直接自資料庫投影取得任務視圖 (Direct DB Projection)
     *
     * @param id 任務 64 位元主鍵
     * @return 任務投影視圖
     */
    Optional<TaskGottenView> findProjectedById(Long id);

    /**
     * 依業務單號直接自資料庫投影取得任務視圖 (Direct DB Projection)
     *
     * @param taskNo 任務流水單號
     * @return 任務投影視圖
     */
    Optional<TaskGottenView> findProjectedByTaskNo(String taskNo);
}
