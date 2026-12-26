package com.blcpgt.sdk.rabbitmq.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * RabbitMQ SDK 外部化配置屬性 ({@code blcpgt.rabbitmq.*})
 * <p>
 * 伺服器連線位址與憑證一律由下游業務微服務於 {@code spring.rabbitmq.*} 自行定義；
 * 本屬性類控制 SDK 自動裝配開關、底層 AMQP 協議版本切換（{@code amqp-0-9-1} / {@code amqp-1-0}）、
 * 延遲模式、Confirm/Returns 觀測回呼以及消費端毒丸訊息恢復策略。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
@Data
@ConfigurationProperties(prefix = "blcpgt.rabbitmq")
public class RabbitSdkProperties {

    /**
     * RabbitMQ 底層通訊協議列舉
     */
    public enum Protocol {
        /**
         * 傳統 AMQP 0.9.1 協議（透過 {@code spring-rabbit} / {@code RabbitTemplate}）
         */
        AMQP_0_9_1,

        /**
         * RabbitMQ 4.x 原生 AMQP 1.0 協議（透過 {@code spring-rabbitmq-client} / {@code RabbitAmqpTemplate}）
         */
        AMQP_1_0
    }

    /**
     * 是否啟用 RabbitMQ SDK 自動裝配 (預設: true)
     */
    private boolean enabled = true;

    /**
     * RabbitMQ 通訊協議選擇 (預設: {@link Protocol#AMQP_0_9_1}；YAML 可填 {@code amqp-0-9-1} 或 {@code amqp-1-0})
     */
    private Protocol protocol = Protocol.AMQP_0_9_1;

    /**
     * 預設死信交換機名稱 (DLX)
     */
    private String deadLetterExchange = "dlx.direct";

    /**
     * 預設死信佇列名稱 (DLQ)
     */
    private String deadLetterQueue = "dlx.queue";

    /**
     * 是否開啟 RabbitMQ 延遲訊息插件 ({@code x-delayed-message}) 模式 (預設: false，採原生 TTL + DLX)
     */
    private boolean pluginMode = false;

    /**
     * 是否自動掛載 AMQP 0.9.1 {@code ConfirmCallback} 與 {@code ReturnsCallback} 觀測告警回呼 (預設: true)
     */
    private boolean confirmCallbackEnabled = true;

    /**
     * 消費端毒丸訊息防護與死信恢復策略配置 ({@code blcpgt.rabbitmq.recovery.*})
     */
    private Recovery recovery = new Recovery();

    /**
     * 消費端異常恢復細部配置
     */
    @Data
    public static class Recovery {

        /**
         * 是否啟用毒丸防護（自動裝配 {@code MessageRecoverer} 與預設停用無限 {@code requeue}）(預設: true)
         */
        private boolean enabled = true;

        /**
         * 當重試耗盡時，是否主動以 {@code RepublishMessageRecoverer} 轉發至 {@code deadLetterExchange}
         * 並附上異常堆疊標頭 (預設: false，採 {@code RejectAndDontRequeueRecoverer} 拒絕不重入隊交由佇列 DLX)
         */
        private boolean republishToDlq = false;

        /**
         * {@code republishToDlq=true} 時使用之固定死信路由鍵（留空則採 {@code error.<原routingKey>}）
         */
        private String deadLetterRoutingKey = "";
    }
}
