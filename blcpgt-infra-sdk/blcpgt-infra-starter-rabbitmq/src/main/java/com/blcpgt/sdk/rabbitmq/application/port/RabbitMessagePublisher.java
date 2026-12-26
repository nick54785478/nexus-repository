package com.blcpgt.sdk.rabbitmq.application.port;

import com.blcpgt.sdk.core.constant.TraceConstants;
import com.blcpgt.sdk.core.model.BaseEvent;

/**
 * RabbitMQ 即時訊息發布介面 (Public SDK Port)
 * <p>
 * <b>【架構定位】</b><br>
 * 補足 {@link RabbitDelayPublisher} 專注於延遲調度以外的即時訊息發布場景：
 * 當微服務僅引入 {@code blcpgt-infra-starter-rabbitmq} 時，可透過本介面進行一般非延遲之
 * Direct / Topic / Fanout 路由發布或點對點佇列直投。<br>
 * 所有事件載荷統一約束為 {@link BaseEvent}，並自動支援雙協議切換（AMQP 0.9.1 / AMQP 1.0）
 * 與三層 {@code X-Trace-Id} 透傳兜底機制。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
public interface RabbitMessagePublisher {

    /**
     * 全鏈路追蹤識別碼於 AMQP MessageProperties 標頭之標準鍵名
     */
    String TRACE_HEADER = TraceConstants.TRACE_ID_HEADER;

    /**
     * 即時發布業務事件至指定 Exchange 與 RoutingKey (核心方法)
     *
     * @param exchange   目標交換機名稱（傳入空字串 {@code ""} 表示 RabbitMQ 預設 Direct Exchange）
     * @param routingKey 路由鍵（搭配預設 Exchange 時即為目標佇列名稱），不可為 {@code null}
     * @param event      實作 {@link BaseEvent} 的業務事件載荷，不可為 {@code null}
     * @param <E>        事件型別
     */
    <E extends BaseEvent> void publish(String exchange, String routingKey, E event);

    /**
     * 即時直投業務事件至指定佇列（透過預設 Direct Exchange）
     *
     * @param queue 目標佇列名稱，不可為 {@code null}
     * @param event 實作 {@link BaseEvent} 的業務事件載荷，不可為 {@code null}
     * @param <E>   事件型別
     */
    default <E extends BaseEvent> void publishToQueue(String queue, E event) {
        publish("", queue, event);
    }
}
