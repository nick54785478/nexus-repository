package com.blcpgt.sdk.rabbitmq.application.port;

import com.blcpgt.sdk.core.constant.TraceConstants;
import com.blcpgt.sdk.core.model.BaseEvent;
import com.blcpgt.sdk.rabbitmq.application.contract.DelayTaskEnvelope;

/**
 * RabbitMQ 延遲訊息發布介面 (Public SDK Port)
 * <p>
 * <b>【架構定位】</b><br>
 * 本介面為 {@code blcpgt-infra-starter-rabbitmq} 對外暴露的核心延遲調度契約，
 * 採用精簡六角形 SDK 範本（{@code application/port + contract + infra/adapter}）：
 * <ul>
 *   <li><b>強型別事件契約</b>：所有延遲載荷統一約束為 {@link BaseEvent} 實作（支援一般類別、Java 21 {@code record} 與 {@link DelayTaskEnvelope}）。</li>
 *   <li><b>雙模式延遲調度</b>：支援原生 TTL + 死信交換機（DLX）模式與 {@code x-delayed-message} 插件模式。</li>
 *   <li><b>極簡擴充成本</b>：僅需實作核心 {@link #publishDelayed(String, BaseEvent, long)} 方法，
 *       {@link DelayTaskEnvelope} 重載由 {@code default} 方法自動支援。</li>
 *   <li><b>可覆蓋性</b>：預設由 {@code RabbitDelayPublisherImpl} 自動裝配，
 *       下游微服務可註冊自訂 {@code RabbitDelayPublisher} Bean 無痛覆蓋。</li>
 * </ul>
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
public interface RabbitDelayPublisher {

    /**
     * 全鏈路追蹤識別碼於 AMQP MessageProperties 標頭之標準鍵名
     */
    String TRACE_HEADER = TraceConstants.TRACE_ID_HEADER;

    /**
     * 發布具有指定延遲時間的業務事件 (核心方法)
     *
     * @param queueOrRoutingKey 目標佇列名稱或路由鍵
     * @param event             實作 {@link BaseEvent} 的延遲事件載荷，不可為 {@code null}
     * @param delayMillis       預期延遲毫秒數
     * @param <E>               事件型別
     */
    <E extends BaseEvent> void publishDelayed(String queueOrRoutingKey, E event, long delayMillis);

    /**
     * 發布標準延遲任務外殼 {@link DelayTaskEnvelope}
     *
     * @param queueOrRoutingKey 目標佇列名稱或路由鍵
     * @param taskEnvelope      延遲任務外殼（自動讀取 {@link DelayTaskEnvelope#getDelayMillis()}）
     * @param <T>               承載資料型別
     */
    default <T> void publishDelayed(String queueOrRoutingKey, DelayTaskEnvelope<T> taskEnvelope) {
        if (taskEnvelope == null) {
            return;
        }
        publishDelayed(queueOrRoutingKey, taskEnvelope, taskEnvelope.getDelayMillis());
    }
}
