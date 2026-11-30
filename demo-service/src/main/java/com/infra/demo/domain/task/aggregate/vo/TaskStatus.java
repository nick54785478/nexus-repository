package com.infra.demo.domain.task.aggregate.vo;

/**
 * 任務狀態列舉值物件 (Task Status Value Object)
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public enum TaskStatus {
    /**
     * 等待處理中
     */
    PENDING,

    /**
     * 執行處理中
     */
    PROCESSING,

    /**
     * 已完成
     */
    COMPLETED,

    /**
     * 已取消
     */
    CANCELLED
}
