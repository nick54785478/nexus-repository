package com.infra.rabbitmq.application.contract;

/**
 * 派發 RabbitMQ 延遲範例訊息命令 (Dispatch Delay Sample Command)
 * <p>
 * 遵循 AGENTS.md 規範 3-4：{@code V + N + Command}；統一收斂於 {@code application/contract/} 套件。
 * </p>
 *
 * @param bizId        業務標識（若為空由應用層自動生成）
 * @param content      延遲訊息測試內容
 * @param delaySeconds 延遲秒數（小於等於 0 時預設 10 秒）
 * @param useEnvelope  是否封裝為 {@code DelayTaskEnvelope} 投遞（{@code false} 則直接投遞 {@code BaseEvent}）
 */
public record DispatchDelaySampleCommand(
        String bizId,
        String content,
        long delaySeconds,
        boolean useEnvelope
) {
}
