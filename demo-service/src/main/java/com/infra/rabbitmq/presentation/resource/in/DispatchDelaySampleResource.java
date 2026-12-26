package com.infra.rabbitmq.presentation.resource.in;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 派發 RabbitMQ 延遲範例請求載體 (Pure Data Carrier)
 * <p>
 * 遵循 AGENTS.md 規範 3-1：{@code V + N + Resource}，不承擔任何轉換邏輯。
 * </p>
 *
 * @param bizId        業務標識
 * @param content      延遲訊息內容
 * @param delaySeconds 預期延遲秒數
 */
@Schema(description = "派發 RabbitMQ 延遲範例訊息請求")
public record DispatchDelaySampleResource(
        @Schema(description = "業務識別碼", example = "ORD-SAMPLE-001")
        String bizId,

        @Schema(description = "測試訊息內容", example = "驗證 RabbitMQ 雙協議 SDK 延遲投遞")
        String content,

        @Schema(description = "延遲秒數 (預設 10 秒)", example = "5")
        long delaySeconds
) {
}
