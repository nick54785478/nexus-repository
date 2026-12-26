package com.blcpgt.sdk.rabbitmq.infra.adapter.amqp091;

import com.blcpgt.sdk.core.model.BaseEvent;
import com.blcpgt.sdk.rabbitmq.application.port.RabbitMessagePublisher;
import com.blcpgt.sdk.rabbitmq.infra.adapter.RabbitTraceIdResolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.util.Objects;

/**
 * {@link RabbitMessagePublisher} 之 AMQP 0.9.1 預設實作類別 (SDK Outbound Adapter)
 * <p>
 * <b>【架構定位】</b><br>
 * 位於 {@code infra/adapter/amqp091/}，封裝 Spring AMQP {@link RabbitTemplate}，
 * 支援 Direct / Topic / Fanout Exchange 即時路由發布與佇列直投，
 * 並透過 {@link RabbitTraceIdResolver} 自動注入 {@code X-Trace-Id} 全鏈路追蹤標頭。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
@Slf4j
@RequiredArgsConstructor
public class RabbitMessagePublisherImpl implements RabbitMessagePublisher {

    /**
     * Spring Boot 自動裝配之 AMQP 0.9.1 訊息發送模板（已套用 Jackson 3 序列化轉換器）
     */
    private final RabbitTemplate rabbitTemplate;

    /**
     * 透過 AMQP 0.9.1 即時發布業務事件至指定交換機與路由鍵（自動注入 {@code X-Trace-Id} 標頭）
     * <p>
     * <b>【執行流程】</b>
     * <ol>
     *   <li>前置檢核 {@code routingKey} 與 {@code event} 非空；{@code exchange} 為 {@code null} 時正規化為預設 Direct Exchange ({@code ""})。</li>
     *   <li>透過 {@link RabbitTraceIdResolver#resolve(BaseEvent)} 解析三層追蹤碼。</li>
     *   <li>呼叫 {@link RabbitTemplate#convertAndSend} 注入追蹤標頭後立即提交至 Broker。</li>
     * </ol>
     * </p>
     *
     * @param exchange   目標交換機名稱（{@code null} 或 {@code ""} 表示預設 Direct Exchange）
     * @param routingKey 路由鍵或目標佇列名稱，不可為 {@code null}
     * @param event      實作 {@link BaseEvent} 的業務事件載荷，不可為 {@code null}
     * @param <E>        事件型別
     * @throws NullPointerException 當 {@code routingKey} 或 {@code event} 為 {@code null} 時拋出
     */
    @Override
    public <E extends BaseEvent> void publish(String exchange, String routingKey, E event) {
        // 1. 前置參數檢核並正規化 Exchange 名稱
        Objects.requireNonNull(routingKey, "路由鍵或目標佇列 (routingKey) 不得為 null");
        Objects.requireNonNull(event, "業務事件載荷 (BaseEvent) 不得為 null");
        String targetExchange = exchange != null ? exchange : "";

        // 2. 解析三層全鏈路追蹤碼
        String traceId = RabbitTraceIdResolver.resolve(event);
        String eventType = event.getClass().getSimpleName();

        log.debug("[RabbitMQ-SDK] 準備即時發布事件至 Exchange: [{}], RoutingKey: [{}], EventType: [{}], TraceId: [{}]",
                targetExchange, routingKey, eventType, traceId);

        // 3. 提交即時訊息至指定 Exchange / RoutingKey，不寫入任何延遲屬性
        rabbitTemplate.convertAndSend(targetExchange, routingKey, event,
                amqpMessage -> applyTraceHeader(amqpMessage, traceId));

        log.debug("[RabbitMQ-SDK] 即時事件已提交至 RabbitMQ Broker, Exchange: [{}], RoutingKey: [{}], EventType: [{}], TraceId: [{}]",
                targetExchange, routingKey, eventType, traceId);
    }

    /**
     * 為即時 AMQP 訊息寫入全鏈路追蹤標頭 {@code X-Trace-Id}
     *
     * @param amqpMessage 待後處理之原始 AMQP 訊息
     * @param traceId     已解析之非空追蹤碼
     * @return 完成標頭寫入之 AMQP 訊息
     */
    private Message applyTraceHeader(Message amqpMessage, String traceId) {
        amqpMessage.getMessageProperties().setHeader(TRACE_HEADER, traceId);
        return amqpMessage;
    }
}
