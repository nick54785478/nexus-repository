package com.infra.rabbitmq.application.contract;

/**
 * RabbitMQ 延遲範例派發結果 DTO (Pure Data Carrier)
 * <p>
 * 遵循 AGENTS.md 規範：純資料載體，不包含任何轉換邏輯；統一收斂於 {@code application/contract/} 套件。
 * </p>
 *
 * @param bizId        業務標識
 * @param delaySeconds 實際延遲秒數
 * @param protocol     當前運作之 RabbitMQ 協議（{@code AMQP_0_9_1} 或 {@code AMQP_1_0}）
 * @param adapterName  實際執行投遞的 SDK Adapter 類別簡名
 * @param dispatchMode 投遞載荷模式（{@code BASE_EVENT} 或 {@code DELAY_TASK_ENVELOPE}）
 * @param message      派發狀態說明
 */
public record DelaySampleDispatchedResult(
        String bizId,
        long delaySeconds,
        String protocol,
        String adapterName,
        String dispatchMode,
        String message
) {
}
