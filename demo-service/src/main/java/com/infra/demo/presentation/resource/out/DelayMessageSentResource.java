package com.infra.demo.presentation.resource.out;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 延遲訊息已發送響應載體 (Delay Message Sent Resource)
 * <p>
 * <b>【命名與設計規範】</b><br>
 * 遵循 AGENTS.md 規範 3-2：Response 命名格式為 {@code N + Ved + Resource}。<br>
 * 作為純資料載體，封裝 RabbitMQ 延遲佇列投遞結果。
 * </p>
 *
 * @param bizId        業務識別碼
 * @param delaySeconds 設定之延遲秒數
 * @param status       投遞狀態說明
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Schema(description = "延遲訊息已發送響應載體")
public record DelayMessageSentResource(
        @Schema(description = "業務標識碼", example = "ORDER-8888")
        String bizId,

        @Schema(description = "設定之延遲秒數", example = "10")
        long delaySeconds,

        @Schema(description = "投遞狀態說明", example = "延遲訊息已成功投遞至 RabbitMQ，將於 10 秒後自動到期觸發消費")
        String status
) {
}
