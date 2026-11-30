package com.infra.rabbitmq.template;

import com.infra.rabbitmq.config.InfraRabbitProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

/**
 * 企業級增強型 RabbitMQ 訊息發送底層模板 (Enhanced RabbitMQ Execution Template)
 * <p>
 * <b>【架構定位】</b><br>
 * 本類別屬於 {@code core-starter-rabbitmq} 的核心基礎設施執行模板，位於 Port-Adapter 架構的最底層。
 * 統一封裝 Spring 原生 {@link RabbitTemplate} 的網路投遞、延遲策略與訊息屬性增強，
 * 作為 {@link com.infra.rabbitmq.adapter.RabbitDelayQueuePublisherAdapter} 委託調用的底層發送引擎。
 * </p>
 * <p>
 * <b>【核心特性】</b>
 * <ul>
 *   <li><b>雙模式延遲調度支援 (Dual Delayed Mode)：</b>
 *     <ul>
 *       <li><b>TTL + 死信交換機 (DLX 模式，預設)：</b>基於 AMQP 訊息的 {@code expiration} 屬性設定存活時間，
 *           逾期後由 RabbitMQ 路由至死信隊列，適用於標準原生 RabbitMQ 叢集。</li>
 *       <li><b>外掛模式 (Plugin 模式)：</b>啟用 {@code x-delayed-message} 外掛時，自動向標頭寫入 {@code x-delay} 毫秒數，
 *           支援任意時長的精準延遲調度。</li>
 *     </ul>
 *   </li>
 *   <li><b>全鏈路追蹤自動透傳 (Distributed Tracing)：</b>自動從日誌上下文 {@link MDC} 中讀取 {@code traceId}，
 *       並寫入 AMQP 訊息標頭（Message Properties Header）之 {@code X-Trace-Id}，確保異步調度任務的可追蹤性。</li>
 *   <li><b>非同步回呼與觀測日誌：</b>在發送前後輸出目標 RoutingKey、延遲時長與 TraceId 的結構化偵錯日誌。</li>
 * </ul>
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 * @see org.springframework.amqp.rabbit.core.RabbitTemplate
 * @see com.infra.rabbitmq.config.InfraRabbitProperties
 */
@Slf4j
@RequiredArgsConstructor
public class InfraRabbitTemplate {

    /**
     * 全鏈路追蹤識別碼於 AMQP MessageProperties 標頭之標準鍵名
     */
    public static final String TRACE_HEADER = "X-Trace-Id";

    /**
     * Spring AMQP 官方提供的原生操作模板
     */
    private final RabbitTemplate rabbitTemplate;

    /**
     * RabbitMQ 模組外部化配置屬性 (控制 TTL 或外掛模式)
     */
    private final InfraRabbitProperties properties;

    /**
     * 發送延遲訊息至指定隊列或交換機
     * <p>
     * <b>處理流程：</b>
     * <ol>
     *   <li>讀取當前執行緒之 {@link MDC} traceId。</li>
     *   <li>透過 {@link org.springframework.amqp.core.MessagePostProcessor} 動態攔截並加工原始 AMQP 訊息。</li>
     *   <li>依據配置模式注入延遲屬性（{@code expiration} 或 {@code x-delay}）。</li>
     *   <li>將 {@code traceId} 寫入 AMQP Header 以實現跨服務追蹤。</li>
     *   <li>委託 {@link RabbitTemplate#convertAndSend} 執行序列化與網路發送。</li>
     * </ol>
     * </p>
     *
     * @param routingKey  目標路由鍵（Routing Key）或隊列名稱
     * @param payload     任務載荷本體（將透過 RabbitTemplate 配置之 MessageConverter 序列化）
     * @param delayMillis 預期延遲毫秒數（例如 30 分鐘超時未支付即為 {@code 1800000L}）
     */
    public void sendDelayed(String routingKey, Object payload, long delayMillis) {
        String traceId = MDC.get("traceId");

        log.debug("[RabbitMQ-Producer] 準備投遞延遲任務至 RoutingKey: [{}], 延遲時長: [{} ms], TraceId: [{}]",
                routingKey, delayMillis, traceId);

        rabbitTemplate.convertAndSend(routingKey, payload, message -> {
            // 1. 動態寫入延遲時間 (依據配置切換外掛模式或 TTL 原生模式)
            if (properties.isPluginMode()) {
                message.getMessageProperties().setHeader("x-delay", delayMillis);
            } else {
                message.getMessageProperties().setExpiration(String.valueOf(delayMillis));
            }

            // 2. MDC 全鏈路追蹤 ID 透傳至 AMQP MessageProperties 標頭
            if (traceId != null && !traceId.isBlank()) {
                message.getMessageProperties().setHeader(TRACE_HEADER, traceId);
            }

            return message;
        });

        log.debug("[RabbitMQ-Producer] ✅ 延遲任務已成功提交至 RabbitMQ Broker, RoutingKey: [{}]", routingKey);
    }
}
