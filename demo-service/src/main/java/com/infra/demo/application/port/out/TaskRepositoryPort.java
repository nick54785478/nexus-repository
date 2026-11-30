package com.infra.demo.application.port.out;

import com.infra.demo.domain.task.aggregate.root.Task;
import com.infra.demo.domain.task.aggregate.vo.TaskId;
import com.infra.demo.domain.task.aggregate.vo.TaskNo;

import java.util.Optional;

/**
 * 任務持久化儲存庫 Outbound Port 契約
 * <p>
 * <b>【架構規範約束】</b><br>
 * 遵循 AGENTS.md 規範：Outbound Port 一律以 {@code Port} 結尾。<br>
 * <b>嚴禁接發技術類物件</b>：方法參數與回傳型別嚴禁出現 JPA Entity、Connection 等技術物件，僅允許領域聚合根或 Value Object。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public interface TaskRepositoryPort {

    /**
     * 持久化儲存任務聚合根
     *
     * @param task 任務聚合根
     * @return 儲存後之聚合根
     */
    Task save(Task task);

    /**
     * 依 TaskId 查詢任務
     *
     * @param id 任務主鍵值物件
     * @return 任務聚合根 (Optional)
     */
    Optional<Task> findById(TaskId id);

    /**
     * 依 TaskNo 業務連續單號查詢任務
     *
     * @param taskNo 任務單號值物件
     * @return 任務聚合根 (Optional)
     */
    Optional<Task> findByTaskNo(TaskNo taskNo);
}
