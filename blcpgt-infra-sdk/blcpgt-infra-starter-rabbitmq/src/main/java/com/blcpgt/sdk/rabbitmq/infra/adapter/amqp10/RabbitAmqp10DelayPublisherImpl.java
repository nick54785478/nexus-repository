package com.blcpgt.sdk.rabbitmq.infra.adapter.amqp10;

import com.blcpgt.sdk.core.model.BaseEvent;
import com.blcpgt.sdk.rabbitmq.application.port.RabbitDelayPublisher;
import com.blcpgt.sdk.rabbitmq.config.RabbitSdkProperties;
import com.blcpgt.sdk.rabbitmq.infra.adapter.RabbitTraceIdResolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbitmq.client.RabbitAmqpTemplate;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * {@link RabbitDelayPublisher} 之 AMQP 1.0 協議實作類別 (SDK Outbound Adapter — 基於 {@code spring-rabbitmq-client})
 * <p>
 * <b>【架構定位】</b><br>
 * 位於 {@code infra/adapter/amqp10/}，對應 RabbitMQ 4.x 原生 AMQP 1.0 協議，
 * 透過 Spring AMQP 4.2 官方 {@link RabbitAmqpTemplate} 進行非同步延遲投遞與 Broker 結算確認。<br>
 * 與 AMQP 0.9.1 的 {@code RabbitDelayPublisherImpl} 共用同一個 {@link RabbitDelayPublisher} Port，
 * 下游僅需引入 {@code org.springframework.amqp:spring-rabbitmq-client} 並設定
 * {@code blcpgt.rabbitmq.protocol=amqp-1-0} 即可無痛切換，業務程式碼零異動。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
@Slf4j
@RequiredArgsConstructor
public class RabbitAmqp10DelayPublisherImpl implements RabbitDelayPublisher {

    /**
     * Spring AMQP 4.2 提供之 RabbitMQ 原生 AMQP 1.0 非同步操作模板
     */
    private final RabbitAmqpTemplate rabbitAmqpTemplate;

    /**
     * RabbitMQ SDK 外部化配置屬性（用於判定延遲模式 {@code pluginMode}）
     */
    private final RabbitSdkProperties properties;

    /**
     * 透過 AMQP 1.0 非同步發送延遲事件至指定佇列或目標位址（自動注入延遲屬性、{@code X-Trace-Id} 標頭與回呼觀測）
     * <p>
     * <b>【執行流程】</b>
     * <ol>
     *   <li>前置檢核目標位址與事件載荷非空。</li>
     *   <li>透過 {@link RabbitTraceIdResolver#resolve(BaseEvent)} 解析三層追蹤碼。</li>
     *   <li>呼叫 {@link RabbitAmqpTemplate#convertAndSend} 非同步送出並注入延遲與追蹤屬性。</li>
     *   <li>於回傳之 {@link CompletableFuture} 掛載非同步觀測回呼，記錄確認、拒收或例外。</li>
     * </ol>
     * </p>
     *
     * @param queueOrRoutingKey 目標佇列名稱或路由位址，不可為 {@code null}
     * @param event             實作 {@link BaseEvent} 的延遲事件載荷，不可為 {@code null}
     * @param delayMillis       預期延遲毫秒數
     * @param <E>               事件型別
     * @throws NullPointerException 當 {@code queueOrRoutingKey} 或 {@code event} 為 {@code null} 時拋出
     */
    @Override
    public <E extends BaseEvent> void publishDelayed(String queueOrRoutingKey, E event, long delayMillis) {
        // 1. 前置參數檢核
        Objects.requireNonNull(queueOrRoutingKey, "目標佇列或路由位址 (queueOrRoutingKey) 不得為 null");
        Objects.requireNonNull(event, "延遲事件載荷 (BaseEvent) 不得為 null");

        // 2. 解析三層全鏈路追蹤碼
        String traceId = RabbitTraceIdResolver.resolve(event);
        String eventType = event.getClass().getSimpleName();

        log.debug("[RabbitMQ-AMQP1.0-SDK] 準備非同步投遞延遲事件至 Queue: [{}], EventType: [{}], 延遲時長: [{} ms], PluginMode: [{}], TraceId: [{}]",
                queueOrRoutingKey, eventType, delayMillis, properties.isPluginMode(), traceId);

        // 3. 透過 AMQP 1.0 非同步送出並注入延遲與追蹤標頭
        CompletableFuture<Boolean> future = rabbitAmqpTemplate.convertAndSend(queueOrRoutingKey, event,
                amqpMessage -> applyDelayAndTraceHeaders(amqpMessage, delayMillis, traceId));

        // 4. 掛載非同步結算回呼，不阻塞主業務執行緒
        observeAsyncResult(future, queueOrRoutingKey, eventType, traceId);
    }

    /**
     * 為 AMQP 1.0 訊息注入延遲屬性（{@code x-delay} 或 {@code expiration}）與 {@code X-Trace-Id} 標頭
     *
     * @param amqpMessage 待後處理之原始 AMQP 訊息
     * @param delayMillis 預期延遲毫秒數
     * @param traceId     已解析之非空追蹤碼
     * @return 完成標頭與屬性注入之 AMQP 訊息
     */
    private Message applyDelayAndTraceHeaders(Message amqpMessage, long delayMillis, String traceId) {
        if (properties.isPluginMode()) {
            // 插件模式：寫入 x-delay 延遲標頭
            amqpMessage.getMessageProperties().setHeader("x-delay", delayMillis);
        } else {
            // 原生模式：寫入單筆 TTL (expiration)，到期後由 DLX 死信轉發
            amqpMessage.getMessageProperties().setExpiration(String.valueOf(delayMillis));
        }

        amqpMessage.getMessageProperties().setHeader(TRACE_HEADER, traceId);
        return amqpMessage;
    }

    /**
     * 掛載 AMQP 1.0 非同步結算回呼，分別記錄異常失敗、Broker 確認接收與 Broker 拒收告警
     *
     * @param future            {@link RabbitAmqpTemplate#convertAndSend} 回傳之非同步確認結果（可能為 {@code null}）
     * @param queueOrRoutingKey 目標佇列名稱或路由位址（供日誌定位）
     * @param eventType         事件型別簡名（供日誌定位）
     * @param traceId           全鏈路追蹤碼（供日誌關聯）
     */
    private void observeAsyncResult(
            CompletableFuture<Boolean> future,
            String queueOrRoutingKey,
            String eventType,
            String traceId) {
        if (future == null) {
            return;
        }
        future.whenComplete((accepted, ex) -> {
            if (ex != null) {
                log.error("[RabbitMQ-AMQP1.0-SDK] 延遲事件投遞失敗！Queue: [{}], EventType: [{}], TraceId: [{}], 原因: {}",
                        queueOrRoutingKey, eventType, traceId, ex.getMessage(), ex);
            } else if (Boolean.TRUE.equals(accepted)) {
                log.debug("[RabbitMQ-AMQP1.0-SDK] 延遲事件已獲 Broker 確認接收！Queue: [{}], EventType: [{}], TraceId: [{}]",
                        queueOrRoutingKey, eventType, traceId);
            } else {
                log.warn("[RabbitMQ-AMQP1.0-SDK] 延遲事件未獲 Broker 確認接收 (accepted=false)！Queue: [{}], EventType: [{}], TraceId: [{}]",
                        queueOrRoutingKey, eventType, traceId);
            }
        });
    }
}
