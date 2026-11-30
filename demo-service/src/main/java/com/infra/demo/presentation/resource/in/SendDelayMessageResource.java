package com.infra.demo.presentation.resource.in;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 發送延遲訊息請求載體 (Send Delay Message Resource)
 * <p>
 * <b>【命名與設計規範】</b><br>
 * 遵循 AGENTS.md 規範 3-1：Request 命名格式為 {@code V + N + Resource}。<br>
 * 作為純資料載體，供 RabbitMQ 延遲佇列獨立測試使用。
 * </p>
 *
 * @param bizId        業務識別碼 (選填，未填時自動生成)
 * @param content      測試訊息內容
 * @param delaySeconds 延遲秒數 (經由 RabbitMQ TTL+DLX 延遲後派發)
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Schema(description = "發送延遲測試訊息請求載體")
public record SendDelayMessageResource(
        @Schema(description = "業務標識 (選填，未填則自動生成)", example = "ORDER-8888")
        String bizId,

        @Schema(description = "測試內容", example = "RabbitMQ 延遲調度測試內容")
        String content,

        @Schema(description = "延遲秒數 (預設 10 秒)", example = "10")
        long delaySeconds
) {
}
