package com.infra.demo.application.dto;

import java.io.Serializable;
import java.time.Instant;

/**
 * 任務查詢結果資料傳輸物件 (Task Gotten Result DTO)
 * <p>
 * <b>【命名與設計規範】</b><br>
 * 遵循 AGENTS.md 規範：{@code N + Gotten + Result}。<br>
 * <b>嚴守純資料載體原則</b>：嚴禁在內部編寫 {@code fromDomain} 轉換邏輯，轉換統一由 {@code TaskDtoAssembler} 負責。
 * </p>
 *
 * @param id          任務技術主鍵
 * @param taskNo      任務業務單號
 * @param title       任務標題
 * @param description 任務描述
 * @param status      任務狀態
 * @param version     業務版本號
 * @param createdAt   建立時間戳
 * @param completedAt 完成時間戳
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record TaskGottenResult(
        Long id,
        String taskNo,
        String title,
        String description,
        String status,
        Integer version,
        Instant createdAt,
        Instant completedAt
) implements Serializable {

    /**
     * 向後相容過載建構子 (預設版本號為 0)
     */
    public TaskGottenResult(Long id, String taskNo, String title, String description, String status,
                            Instant createdAt, Instant completedAt) {
        this(id, taskNo, title, description, status, 0, createdAt, completedAt);
    }
}
