package com.infra.demo.application.view;

import java.io.Serializable;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * 任務查詢投影視圖 (Task Gotten View Projection)
 * <p>
 * <b>【CQRS 架構與命名規範】</b><br>
 * 遵循 AGENTS.md 規範 3-7：{@code N + Gotten + View}。<br>
 * 作為 CQRS 讀取模型 (Query Model / Read Side) 的專屬投影載體，與命令端的 {@code TaskGottenResult} 嚴格分離。<br>
 * 支援 JPA Direct DB Constructor Projection，可由資料庫查詢直接實例化，包含版本號 {@code version}。<br>
 * <b>嚴守純資料載體原則</b>：嚴禁在內部編寫業務轉換邏輯。
 * </p>
 *
 * @param id          任務技術主鍵
 * @param taskNo      任務業務單號
 * @param title       任務標題
 * @param description 任務描述
 * @param status      任務狀態
 * @param version     樂觀鎖業務版本號
 * @param createdAt   建立時間戳
 * @param completedAt 完成時間戳
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record TaskGottenView(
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
     * JPA Direct Constructor Projection 專屬建構子 (帶版本號)
     * <p>
     * 支援 JPQL {@code SELECT new ...} 直接將實體之 {@link LocalDateTime} 轉換為 {@link Instant}。
     * </p>
     */
    public TaskGottenView(Long id, String taskNo, String title, String description, String status, Integer version,
                          LocalDateTime createdAt, Instant completedAt) {
        this(
                id,
                taskNo,
                title,
                description,
                status,
                version != null ? version : 0,
                createdAt != null ? createdAt.atZone(ZoneId.systemDefault()).toInstant() : null,
                completedAt
        );
    }

    /**
     * 向後相容過載建構子 (預設版本號為 0)
     */
    public TaskGottenView(Long id, String taskNo, String title, String description, String status,
                          Instant createdAt, Instant completedAt) {
        this(id, taskNo, title, description, status, 0, createdAt, completedAt);
    }
}
