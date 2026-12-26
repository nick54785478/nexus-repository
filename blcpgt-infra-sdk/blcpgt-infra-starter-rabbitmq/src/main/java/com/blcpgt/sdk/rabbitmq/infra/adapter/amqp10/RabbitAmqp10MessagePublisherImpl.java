package com.blcpgt.sdk.rabbitmq.infra.adapter.amqp10;

import com.blcpgt.sdk.core.model.BaseEvent;
import com.blcpgt.sdk.rabbitmq.application.port.RabbitMessagePublisher;
import com.blcpgt.sdk.rabbitmq.infra.adapter.RabbitTraceIdResolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbitmq.client.RabbitAmqpTemplate;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * {@link RabbitMessagePublisher} 之 AMQP 1.0 協議實作類別 (SDK Outbound Adapter — 基於 {@code spring-rabbitmq-client})
 * <p>
 * <b>【架構定位】</b><br>
 * 位於 {@code infra/adapter/amqp10/}，對應 RabbitMQ 4.x 原生 AMQP 1.0 協議，
 * 透過 {@link RabbitAmqpTemplate} 進行非同步即時發布：
 * 當 {@code exchange} 為空白時自動走佇列直投多載，否則走指定 Exchange + RoutingKey 路由，
 * 並掛載 {@link CompletableFuture} 結算回呼觀測日誌。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
@Slf4j
@RequiredArgsConstructor
public class RabbitAmqp10MessagePublisherImpl implements RabbitMessagePublisher {

    /**
     * Spring AMQP 4.2 提供之 RabbitMQ 原生 AMQP 1.0 非同步操作模板
     */
    private final RabbitAmqpTemplate rabbitAmqpTemplate;

    /**
     * 透過 AMQP 1.0 非同步即時發布業務事件並自動注入 {@code X-Trace-Id} 標頭
     * <p>
     * <b>【執行流程】</b>
     * <ol>
     *   <li>前置檢核 {@code routingKey} 與 {@code event} 非空。</li>
     *   <li>透過 {@link RabbitTraceIdResolver#resolve(BaseEvent)} 解析三層追蹤碼。</li>
     *   <li>依 {@code exchange} 是否空白，自動分派至佇列直投或具名 Exchange 路由多載發送。</li>
     *   <li>掛載非同步結算觀測回呼，記錄確認、拒收或異常堆疊。</li>
     * </ol>
     * </p>
     *
     * @param exchange   目標交換機名稱（為 {@code null} 或空白時以佇列直投模式呼叫單參數位址多載）
     * @param routingKey 路由鍵或目標佇列名稱，不可為 {@code null}
     * @param event      實作 {@link BaseEvent} 的業務事件載荷，不可為 {@code null}
     * @param <E>        事件型別
     * @throws NullPointerException 當 {@code routingKey} 或 {@code event} 為 {@code null} 時拋出
     */
    @Override
    public <E extends BaseEvent> void publish(String exchange, String routingKey, E event) {
        // 1. 前置參數檢核
        Objects.requireNonNull(routingKey, "路由鍵或目標佇列 (routingKey) 不得為 null");
        Objects.requireNonNull(event, "業務事件載荷 (BaseEvent) 不得為 null");

        // 2. 解析三層全鏈路追蹤碼並判定是否為直投佇列模式
        String traceId = RabbitTraceIdResolver.resolve(event);
        String eventType = event.getClass().getSimpleName();
        boolean directToQueue = exchange == null || exchange.isBlank();
        String normalizedExchange = directToQueue ? "" : exchange;

        log.debug("[RabbitMQ-AMQP1.0-SDK] 準備非同步即時發布事件至 Exchange: [{}], RoutingKey: [{}], EventType: [{}], TraceId: [{}]",
                normalizedExchange, routingKey, eventType, traceId);

        // 3. 依是否指定具名 Exchange 呼叫對應之 RabbitAmqpTemplate 非同步發送多載
        CompletableFuture<Boolean> future = directToQueue
                ? rabbitAmqpTemplate.convertAndSend(routingKey, event,
                        amqpMessage -> applyTraceHeader(amqpMessage, traceId))
                : rabbitAmqpTemplate.convertAndSend(exchange, routingKey, event,
                        amqpMessage -> applyTraceHeader(amqpMessage, traceId));

        // 4. 掛載非同步 Broker 結算回呼觀測
        observeAsyncResult(future, normalizedExchange, routingKey, eventType, traceId);
    }

    /**
     * 為即時 AMQP 1.0 訊息寫入全鏈路追蹤標頭 {@code X-Trace-Id}
     *
     * @param amqpMessage 待後處理之原始 AMQP 訊息
     * @param traceId     已解析之非空追蹤碼
     * @return 完成標頭寫入之 AMQP 訊息
     */
    private Message applyTraceHeader(Message amqpMessage, String traceId) {
        amqpMessage.getMessageProperties().setHeader(TRACE_HEADER, traceId);
        return amqpMessage;
    }

    /**
     * 掛載 AMQP 1.0 非同步結算回呼，分別記錄異常失敗、Broker 確認接收與 Broker 拒收告警
     *
     * @param future     {@link RabbitAmqpTemplate#convertAndSend} 回傳之非同步確認結果（可能為 {@code null}）
     * @param exchange   目標交換機名稱（直投時為空字串，供日誌定位）
     * @param routingKey 路由鍵或目標佇列名稱（供日誌定位）
     * @param eventType  事件型別簡名（供日誌定位）
     * @param traceId    全鏈路追蹤碼（供日誌關聯）
     */
    private void observeAsyncResult(
            CompletableFuture<Boolean> future,
            String exchange,
            String routingKey,
            String eventType,
            String traceId) {
        if (future == null) {
            return;
        }
        future.whenComplete((accepted, ex) -> {
            if (ex != null) {
                log.error("[RabbitMQ-AMQP1.0-SDK] 即時事件投遞失敗！Exchange: [{}], RoutingKey: [{}], EventType: [{}], TraceId: [{}], 原因: {}",
                        exchange, routingKey, eventType, traceId, ex.getMessage(), ex);
            } else if (Boolean.TRUE.equals(accepted)) {
                log.debug("[RabbitMQ-AMQP1.0-SDK] 即時事件已獲 Broker 確認接收！Exchange: [{}], RoutingKey: [{}], EventType: [{}], TraceId: [{}]",
                        exchange, routingKey, eventType, traceId);
            } else {
                log.warn("[RabbitMQ-AMQP1.0-SDK] 即時事件未獲 Broker 確認接收 (accepted=false)！Exchange: [{}], RoutingKey: [{}], EventType: [{}], TraceId: [{}]",
                        exchange, routingKey, eventType, traceId);
            }
        });
    }
}
