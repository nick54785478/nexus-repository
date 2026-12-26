package com.blcpgt.sdk.kafka.application.port;

import com.blcpgt.sdk.kafka.iface.BaseEventHandler;
import com.blcpgt.sdk.core.constant.TraceConstants;
import com.blcpgt.sdk.core.model.BaseEvent;
import com.blcpgt.sdk.kafka.application.contract.EventMessage;

import java.util.Collection;

/**
 * Kafka 訊息發布介面 (Public SDK API)
 * <p>
 * <b>【架構定位】</b><br>
 * 本介面為 {@code blcpgt-infra-starter-kafka} 對外暴露的核心訊息發布契約，
 * 遵循個人 SDK 扁平化 {@code Interface + contract + Impl} 設計準則：
 * <ul>
 *   <li><b>純粹業務載荷契約</b>：呼叫端僅需傳入實作 {@link BaseEvent} 的純業務事件物件（無須重複宣告 {@code eventId}、{@code targetId}、{@code occurredAt} 等樣板欄位）。</li>
 *   <li><b>自動生成並聚合中繼資料</b>：實作端於發布時統一生成 {@code eventId}、{@code eventType}、{@code occurredAt}、{@code traceId} 並結合 {@code targetId} 與業務事件聚合為 {@link EventMessage}。</li>
 *   <li><b>Jackson JSON 序列化投遞</b>：透過 Jackson 將聚合後的 {@code EventMessage} 轉換為標準 JSON 字串後投遞至目標 Topic，供下游 {@link BaseEventHandler} (Consumer) 消費。</li>
 *   <li><b>可覆蓋性</b>：預設由 {@code KafkaMessagePublisherImpl} 自動裝配，下游專案可註冊自訂 {@code KafkaMessagePublisher} Bean 無痛覆蓋。</li>
 * </ul>
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
public interface KafkaMessagePublisher {

    /**
     * 全鏈路追蹤識別碼於 Kafka Record Header 之標準鍵名
     */
    String TRACE_HEADER = TraceConstants.TRACE_ID_HEADER;

    /**
     * 事件唯一識別碼於 Kafka Record Header 之標準鍵名
     */
    String EVENT_ID_HEADER = "X-Event-Id";

    /**
     * 事件型別名稱於 Kafka Record Header 之標準鍵名
     */
    String EVENT_TYPE_HEADER = "X-Event-Type";

    /**
     * 單筆發布業務事件至指定主題並指定目標識別碼 / 分區鍵值 (核心方法，保證同 targetId 分區循序性)
     * <p>
     * 內部將自動生成 {@code eventId}、{@code eventType}、{@code occurredAt} 與 {@code traceId}，
     * 並聚合為 {@link EventMessage} 透過 Jackson 轉為 JSON 後發布。
     * </p>
     *
     * @param topic    目標主題名稱，不可為空
     * @param targetId 目標實體識別碼（同步作為 Kafka Partition Key 保序，並寫入封裝中繼資料；若為 {@code null} 則採預設分區策略）
     * @param event    實作 {@link BaseEvent} 的純業務事件載荷，不可為 {@code null}
     * @param <E>      事件型別
     */
    <E extends BaseEvent> void publish(String topic, String targetId, E event);

    /**
     * 單筆發布業務事件至指定主題 (不指定分區鍵，由 Kafka 預設分區器負載均衡)
     *
     * @param topic 目標主題名稱
     * @param event 實作 {@link BaseEvent} 的純業務事件載荷
     * @param <E>   事件型別
     */
    default <E extends BaseEvent> void publish(String topic, E event) {
        publish(topic, null, event);
    }

    /**
     * 批次發布多筆業務事件至指定主題並指定統一目標識別碼 / 分區鍵值
     *
     * @param topic    目標主題名稱
     * @param targetId 統一目標識別碼（Partition Key）
     * @param events   事件載荷集合（為 {@code null} 或空集合時直接忽略）
     * @param <E>      事件型別
     */
    default <E extends BaseEvent> void publishAll(String topic, String targetId, Collection<E> events) {
        if (events == null || events.isEmpty()) {
            return;
        }
        for (E event : events) {
            publish(topic, targetId, event);
        }
    }

    /**
     * 批次發布多筆業務事件至指定主題 (不指定分區鍵)
     *
     * @param topic  目標主題名稱
     * @param events 事件載荷集合（為 {@code null} 或空集合時直接忽略）
     * @param <E>    事件型別
     */
    default <E extends BaseEvent> void publishAll(String topic, Collection<E> events) {
        if (events == null || events.isEmpty()) {
            return;
        }
        for (E event : events) {
            publish(topic, event);
        }
    }
}
