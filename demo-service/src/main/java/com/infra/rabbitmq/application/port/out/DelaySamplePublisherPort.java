package com.infra.rabbitmq.application.port.out;

import com.infra.rabbitmq.application.contract.DelaySampleTriggeredEvent;

/**
 * 延遲範例訊息發布出站埠 (Outbound Port)
 * <p>
 * <b>【六角形架構定位】</b><br>
 * 遵循 AGENTS.md 規範 3-8：Outbound Port 位於應用層 {@code application/port/out/} 且一律以 {@code Port} 結尾。
 * 此介面隔離應用層與底層訊息中介軟體（如 RabbitMQ SDK、AMQP 協議細節、Queue 名稱與外殼封裝），
 * 所有方法傳參與回傳值皆為純業務契約與基本型別，嚴禁洩漏任何基礎設施技術物件。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public interface DelaySamplePublisherPort {

    /**
     * 直接以純業務事件載荷發布延遲訊息
     *
     * @param event       延遲範例觸發事件
     * @param delayMillis 延遲時間（毫秒）
     */
    void publishEvent(DelaySampleTriggeredEvent event, long delayMillis);

    /**
     * 以標準延遲任務外殼封裝並發布延遲訊息
     *
     * @param taskType    任務類型標籤（例如 {@code DELAY_SAMPLE_TASK}）
     * @param event       延遲範例觸發事件
     * @param delayMillis 延遲時間（毫秒）
     * @param traceId     全鏈路追蹤識別碼（可為 {@code null}）
     */
    void publishEnvelope(String taskType, DelaySampleTriggeredEvent event, long delayMillis, String traceId);

    /**
     * 取得當前底層啟用之傳輸協議名稱（例如 {@code AMQP_0_9_1} 或 {@code AMQP_1_0}）
     *
     * @return 協議名稱
     */
    String getActiveProtocol();

    /**
     * 取得實際執行投遞的底層 Adapter 類別簡名
     *
     * @return 底層 Adapter 簡名
     */
    String getAdapterName();

    /**
     * 取得目前投遞目標之延遲佇列名稱
     *
     * @return 目標延遲佇列名稱
     */
    String getTargetQueue();
}
