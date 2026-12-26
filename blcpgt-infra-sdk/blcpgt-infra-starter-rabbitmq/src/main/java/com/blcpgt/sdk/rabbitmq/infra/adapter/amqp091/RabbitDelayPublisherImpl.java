package com.blcpgt.sdk.rabbitmq.infra.adapter.amqp091;

import com.blcpgt.sdk.core.model.BaseEvent;
import com.blcpgt.sdk.rabbitmq.application.port.RabbitDelayPublisher;
import com.blcpgt.sdk.rabbitmq.config.RabbitSdkProperties;
import com.blcpgt.sdk.rabbitmq.infra.adapter.RabbitTraceIdResolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.util.Objects;

/**
 * {@link RabbitDelayPublisher} 之 AMQP 0.9.1 預設實作類別 (SDK Outbound Adapter)
 * <p>
 * <b>【架構定位】</b><br>
 * 位於 {@code infra/adapter/amqp091/}，直接封裝 Spring AMQP 官方 {@link RabbitTemplate} 消除多餘中間轉發層。
 * 接收實作 {@link BaseEvent} 的延遲事件載荷，依 {@link RabbitSdkProperties} 之 {@code pluginMode} 設定支援
 * 「原生 TTL + 死信交換機（DLX）」與「{@code x-delayed-message} 插件」雙延遲模式，
 * 並透過 {@link RabbitTraceIdResolver} 統一透傳 {@code X-Trace-Id} 標頭。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
@Slf4j
@RequiredArgsConstructor
public class RabbitDelayPublisherImpl implements RabbitDelayPublisher {

    /**
     * Spring Boot 自動裝配之 AMQP 0.9.1 訊息發送模板（已套用 Jackson 3 序列化轉換器）
     */
    private final RabbitTemplate rabbitTemplate;

    /**
     * RabbitMQ SDK 外部化配置屬性（用於判定延遲模式 {@code pluginMode}）
     */
    private final RabbitSdkProperties properties;

    /**
     * 透過 AMQP 0.9.1 發送延遲事件至指定佇列或路由鍵（自動注入延遲屬性與 {@code X-Trace-Id} 標頭）
     * <p>
     * <b>【執行流程】</b>
     * <ol>
     *   <li>前置檢核目標佇列與事件載荷非空。</li>
     *   <li>透過 {@link RabbitTraceIdResolver#resolve(BaseEvent)} 解析三層全鏈路追蹤碼。</li>
     *   <li>透過 {@link RabbitTemplate#convertAndSend} 搭配後處理器寫入延遲屬性與 {@code X-Trace-Id} 標頭並提交 Broker。</li>
     * </ol>
     * </p>
     *
     * @param queueOrRoutingKey 目標延遲佇列名稱或路由鍵，不可為 {@code null}
     * @param event             實作 {@link BaseEvent} 的延遲事件載荷，不可為 {@code null}
     * @param delayMillis       預期延遲毫秒數
     * @param <E>               事件型別
     * @throws NullPointerException 當 {@code queueOrRoutingKey} 或 {@code event} 為 {@code null} 時拋出
     */
    @Override
    public <E extends BaseEvent> void publishDelayed(String queueOrRoutingKey, E event, long delayMillis) {
        // 1. 前置參數檢核，避免空指標進入序列化流程
        Objects.requireNonNull(queueOrRoutingKey, "目標佇列或路由鍵 (queueOrRoutingKey) 不得為 null");
        Objects.requireNonNull(event, "延遲事件載荷 (BaseEvent) 不得為 null");

        // 2. 解析三層全鏈路追蹤碼（MDC -> DelayTaskEnvelope -> 兜底 UUID）
        String traceId = RabbitTraceIdResolver.resolve(event);
        String eventType = event.getClass().getSimpleName();

        log.debug("[RabbitMQ-SDK] 準備投遞延遲事件至 RoutingKey: [{}], EventType: [{}], 延遲時長: [{} ms], PluginMode: [{}], TraceId: [{}]",
                queueOrRoutingKey, eventType, delayMillis, properties.isPluginMode(), traceId);

        // 3. 透過預設 Direct Exchange 提交至 AMQP Channel，並於 MessagePostProcessor 寫入延遲屬性與追蹤標頭
        rabbitTemplate.convertAndSend(queueOrRoutingKey, event,
                amqpMessage -> applyDelayAndTraceHeaders(amqpMessage, delayMillis, traceId));

        log.debug("[RabbitMQ-SDK] 延遲事件已提交至 RabbitMQ Broker, RoutingKey: [{}], EventType: [{}], TraceId: [{}]",
                queueOrRoutingKey, eventType, traceId);
    }

    /**
     * 為 AMQP 訊息注入延遲屬性（{@code x-delay} 或 {@code expiration}）與 {@code X-Trace-Id} 追蹤標頭
     *
     * @param amqpMessage 待後處理之原始 AMQP 訊息
     * @param delayMillis 預期延遲毫秒數
     * @param traceId     已解析之非空追蹤碼
     * @return 完成標頭與屬性注入之 AMQP 訊息
     */
    private Message applyDelayAndTraceHeaders(Message amqpMessage, long delayMillis, String traceId) {
        if (properties.isPluginMode()) {
            // 插件模式：寫入 x-delayed-message 專用標頭 x-delay (單位：毫秒)
            amqpMessage.getMessageProperties().setHeader("x-delay", delayMillis);
        } else {
            // 原生模式：寫入單筆訊息 TTL (expiration)，到期後由佇列 DLX 死信路由至工作佇列
            amqpMessage.getMessageProperties().setExpiration(String.valueOf(delayMillis));
        }

        // 寫入全鏈路追蹤標頭，供下游 BaseEventListener 還原 SLF4J MDC
        amqpMessage.getMessageProperties().setHeader(TRACE_HEADER, traceId);
        return amqpMessage;
    }
}
