package com.infra.demo.config;

import com.blcpgt.sdk.rabbitmq.iface.DelayQueueTopology;
import org.springframework.amqp.core.Declarables;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ 延遲死信佇列拓撲配置 (RabbitMQ Topology Config)
 * <p>
 * <b>【架構定位】</b><br>
 * 遵循 AGENTS.md 規範：全域配置統一放置於 {@code config/} 套件中。<br>
 * 透過 SDK 提供之 {@link DelayQueueTopology#ttlPair(String, String)} 一行宣告 TTL + DLX 延遲佇列對；
 * JSON 序列化則直接複用 {@code blcpgt-infra-starter-rabbitmq} 自動裝配之 Jackson 3 {@code JacksonJsonMessageConverter}
 * （不再使用已棄用之 {@code Jackson2JsonMessageConverter}）。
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
     * 透過 SDK 拓撲工具一行宣告延遲緩衝佇列與目標工作佇列
     *
     * @return {@link Declarables}
     */
    @Bean
    public Declarables demoDelayQueues() {
        return DelayQueueTopology.ttlPair(DELAY_TTL_QUEUE, DELAY_WORK_QUEUE);
    }
}
