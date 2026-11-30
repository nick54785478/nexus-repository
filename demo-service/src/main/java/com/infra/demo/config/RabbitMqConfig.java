package com.infra.demo.config;

import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ 延遲死信佇列拓撲與序列化配置 (RabbitMQ Topology & Serialization Config)
 * <p>
 * <b>【架構定位】</b><br>
 * 遵循 AGENTS.md 規範：全域配置統一放置於專案根目錄下的 {@code config/} 套件中。<br>
 * 透過 RabbitMQ 經典的 <b>TTL (Time-To-Live) + DLX (Dead Letter Exchange)</b> 模式實現延遲調度：
 * <ol>
 *   <li><b>延遲緩衝佇列 (TTL Buffer Queue, {@value #DELAY_TTL_QUEUE})</b>：
 *       無任何消費者監聽，訊息在此處依 {@code expiration} 靜置倒數。
 *       配置 {@code x-dead-letter-exchange} 與 {@code x-dead-letter-routing-key} 指向工作佇列。</li>
 *   <li><b>目標工作佇列 (Work Queue, {@value #DELAY_WORK_QUEUE})</b>：
 *       倒數時間到期後，訊息自動死信轉發至此佇列，由消費端驅動配接器監聽處理。</li>
 *   <li><b>JSON 序列化轉換器</b>：註冊 {@link Jackson2JsonMessageConverter} 確保跨進程傳輸之可讀性與相容性。</li>
 * </ol>
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Configuration
public class RabbitMqConfig {

    public static final String DELAY_TTL_QUEUE = "demo.delay.ttl.queue";
    public static final String DELAY_WORK_QUEUE = "demo.delay.queue";

    /**
     * 宣告延遲緩衝佇列 (TTL 靜置倒數，無人消費)
     */
    @Bean
    public Queue delayTtlQueue() {
        return QueueBuilder.durable(DELAY_TTL_QUEUE)
                .deadLetterExchange("") // 預設 Direct Exchange
                .deadLetterRoutingKey(DELAY_WORK_QUEUE) // 到期後轉發至目標工作佇列
                .build();
    }

    /**
     * 宣告目標工作佇列 (由 RabbitDelayTestConsumer 監聽消費)
     */
    @Bean
    public Queue delayWorkQueue() {
        return QueueBuilder.durable(DELAY_WORK_QUEUE).build();
    }

    /**
     * AMQP 訊息 JSON 序列化器
     */
    @Bean
    public MessageConverter rabbitMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}
