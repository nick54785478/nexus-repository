package com.blcpgt.sdk.rabbitmq.infra.adapter.amqp091;

import com.blcpgt.sdk.core.constant.TraceConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.SmartInitializingSingleton;

/**
 * AMQP 0.9.1 {@link RabbitTemplate} 可靠性觀測回呼掛載器 (ConfirmCallback &amp; ReturnsCallback)
 * <p>
 * <b>【架構定位】</b><br>
 * 位於 {@code infra/adapter/amqp091/}，實作 {@link SmartInitializingSingleton}，
 * 於容器所有單例 Bean 初始化完畢後，統一為 {@link RabbitTemplate} 掛載雙可靠性觀測回呼：
 * <ul>
 *   <li><b>ConfirmCallback</b>：當 Broker 拒收（{@code ack=false}）時輸出結構化 ERROR 告警（含 CorrelationId 與原因）。</li>
 *   <li><b>ReturnsCallback</b>：當訊息無法路由至任何 Queue（Unroutable）時輸出結構化 ERROR 告警（含 Exchange、RoutingKey、ReplyCode、ReplyText 與 {@code X-Trace-Id}）。</li>
 * </ul>
 * 若下游微服務已自行設定自訂 {@code ConfirmCallback} 或 {@code ReturnsCallback}，本掛載器將安全捕獲 {@link IllegalStateException} 並讓位不覆寫。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
@Slf4j
@RequiredArgsConstructor
public class RabbitTemplateCallbackInitializer implements SmartInitializingSingleton {

    /**
     * 待掛載觀測回呼之 AMQP 0.9.1 {@link RabbitTemplate}
     */
    private final RabbitTemplate rabbitTemplate;

    /**
     * Spring 單例初始化生命週期回呼：依序嘗試掛載 ConfirmCallback 與 ReturnsCallback
     */
    @Override
    public void afterSingletonsInstantiated() {
        installConfirmCallback();
        installReturnsCallback();
    }

    /**
     * 嘗試為 {@link RabbitTemplate} 掛載預設 {@code ConfirmCallback}；
     * 因每個 {@code RabbitTemplate} 僅允許註冊單一 ConfirmCallback，若下游已自訂則捕捉異常並安全略過
     */
    private void installConfirmCallback() {
        try {
            rabbitTemplate.setConfirmCallback(this::handleConfirm);
        } catch (IllegalStateException ex) {
            log.debug("[RabbitMQ-SDK] 偵測到下游已自行設定 ConfirmCallback，略過 SDK 預設掛載: {}", ex.getMessage());
        }
    }

    /**
     * 嘗試為 {@link RabbitTemplate} 掛載預設 {@code ReturnsCallback}；
     * 若下游已自訂則捕捉 {@link IllegalStateException} 並安全讓位，避免阻斷服務啟動
     */
    private void installReturnsCallback() {
        try {
            rabbitTemplate.setReturnsCallback(this::handleReturn);
        } catch (IllegalStateException ex) {
            log.debug("[RabbitMQ-SDK] 偵測到下游已自行設定 ReturnsCallback，略過 SDK 預設掛載: {}", ex.getMessage());
        }
    }

    /**
     * 處理 Broker Confirm 回呼（成功寫入 DEBUG、NACK 輸出 ERROR 告警）
     *
     * @param correlationData 發送端關聯資料（未指定時為 {@code null}）
     * @param ack             Broker 是否確認接收訊息
     * @param cause           當 {@code ack=false} 時之 Broker 拒收原因說明
     */
    void handleConfirm(CorrelationData correlationData, boolean ack, String cause) {
        String correlationId = correlationData != null ? correlationData.getId() : "N/A";
        if (ack) {
            log.debug("[RabbitMQ-Confirm] Broker 已確認接收訊息: CorrelationId=[{}]", correlationId);
        } else {
            log.error("[RabbitMQ-Confirm] Broker 拒收訊息 (NACK)！CorrelationId=[{}], Cause=[{}]",
                    correlationId, cause);
        }
    }

    /**
     * 處理 Unroutable 退回訊息回呼（從原始訊息萃取 {@code X-Trace-Id} 並輸出路由遺失 ERROR 告警）
     *
     * @param returned 被 Broker 退回的訊息與路由中繼資料（為 {@code null} 時直接略過）
     */
    void handleReturn(ReturnedMessage returned) {
        if (returned == null) {
            return;
        }
        // 自被退回之原始訊息標頭萃取 X-Trace-Id，便於透過日誌回溯上游 API 請求
        Message message = returned.getMessage();
        Object traceId = (message != null && message.getMessageProperties() != null)
                ? message.getMessageProperties().getHeader(TraceConstants.TRACE_ID_HEADER)
                : null;
        log.error("[RabbitMQ-Return] 訊息無法路由至任何佇列 (Unroutable)！Exchange=[{}], RoutingKey=[{}], ReplyCode=[{}], ReplyText=[{}], TraceId=[{}]",
                returned.getExchange(),
                returned.getRoutingKey(),
                returned.getReplyCode(),
                returned.getReplyText(),
                traceId);
    }
}
