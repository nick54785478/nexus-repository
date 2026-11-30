package com.infra.demo.presentation.resource.out;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/**
 * 任務檢索響應載體 (Task Retrieved Resource)
 */
@Schema(description = "任務檢索響應載體")
public record TaskRetrievedResource(
        @Schema(description = "任務技術主鍵")
        Long id,

        @Schema(description = "任務業務單號")
        String taskNo,

        @Schema(description = "任務標題")
        String title,

        @Schema(description = "任務描述")
        String description,

        @Schema(description = "任務狀態")
        String status,

        @Schema(description = "樂觀鎖版本號")
        Integer version,

        @Schema(description = "建立時間戳")
        Instant createdAt,

        @Schema(description = "完成時間戳")
        Instant completedAt
) {
    public TaskRetrievedResource(Long id, String taskNo, String title, String description, String status,
                                 Instant createdAt, Instant completedAt) {
        this(id, taskNo, title, description, status, 0, createdAt, completedAt);
    }
}
