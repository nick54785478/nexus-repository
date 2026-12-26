package com.infra.rabbitmq.presentation.resource.out;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * RabbitMQ 延遲範例派發回應載體 (Pure Data Carrier)
 * <p>
 * 遵循 AGENTS.md 規範 3-2：{@code N + Ved + Resource}，不承擔任何轉換邏輯。
 * </p>
 *
 * @param bizId        業務標識
 * @param delaySeconds 延遲秒數
 * @param protocol     當前啟用之 AMQP 協議
 * @param adapterName  底層 SDK Adapter 名稱
 * @param dispatchMode 投遞載荷模式
 * @param status       狀態說明
 */
@Schema(description = "RabbitMQ 延遲範例訊息派發回應")
public record DelaySampleDispatchedResource(
        @Schema(description = "業務識別碼")
        String bizId,

        @Schema(description = "延遲秒數")
        long delaySeconds,

        @Schema(description = "當前啟用之 RabbitMQ 協議 (AMQP_0_9_1 / AMQP_1_0)")
        String protocol,

        @Schema(description = "實際執行的 SDK Adapter 實作類")
        String adapterName,

        @Schema(description = "載荷模式 (BASE_EVENT / DELAY_TASK_ENVELOPE)")
        String dispatchMode,

        @Schema(description = "派發結果狀態說明")
        String status
) {
}
