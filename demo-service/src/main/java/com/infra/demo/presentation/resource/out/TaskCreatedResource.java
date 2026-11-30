package com.infra.demo.presentation.resource.out;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/**
 * 任務建立響應載體 (Task Created Resource)
 * <p>
 * 遵循 AGENTS.md 規範：響應物件命名為 {@code N + Ved + Resource}。
 * </p>
 */
@Schema(description = "任務建立成功響應載體")
public record TaskCreatedResource(
        @Schema(description = "雪花演算法技術主鍵 (64-bit Long)", example = "1795874553370")
        Long id,

        @Schema(description = "資料庫悲觀鎖單調連續業務單號", example = "TSK-20261129-000001")
        String taskNo,

        @Schema(description = "任務標題", example = "完成基礎設施驗證測試")
        String title,

        @Schema(description = "任務當前狀態", example = "PENDING")
        String status,

        @Schema(description = "樂觀鎖版本號", example = "0")
        Integer version,

        @Schema(description = "任務建立時間戳")
        Instant createdAt
) {
    public TaskCreatedResource(Long id, String taskNo, String title, String status, Instant createdAt) {
        this(id, taskNo, title, status, 0, createdAt);
    }
}
