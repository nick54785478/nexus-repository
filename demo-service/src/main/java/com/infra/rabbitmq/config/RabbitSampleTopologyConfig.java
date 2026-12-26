package com.infra.rabbitmq.config;

import com.blcpgt.sdk.rabbitmq.iface.DelayQueueTopology;
import org.springframework.amqp.core.Declarables;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ Sample 獨立佇列拓撲配置 (Sample TTL + DLX Topology Configuration)
 * <p>
 * 透過 {@code blcpgt-infra-starter-rabbitmq} 提供之 {@link DelayQueueTopology#ttlPair(String, String)}
 * 以零樣板方式宣告兩組獨立延遲拓撲：
 * <ul>
 *   <li>{@value #SAMPLE_DELAY_TTL_QUEUE} -> {@value #SAMPLE_DELAY_WORK_QUEUE}（純業務事件）</li>
 *   <li>{@value #SAMPLE_ENVELOPE_DELAY_TTL_QUEUE} -> {@value #SAMPLE_ENVELOPE_DELAY_WORK_QUEUE}（標準任務外殼）</li>
 * </ul>
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Configuration
public class RabbitSampleTopologyConfig {

    /**
     * 純業務事件延遲緩衝佇列（TTL 到期後透過預設 Direct Exchange 轉發至工作佇列）
     */
    public static final String SAMPLE_DELAY_TTL_QUEUE = "sample.delay.ttl.queue";

    /**
     * 純業務事件目標工作佇列（由 {@code RabbitDelaySampleConsumer} 繼承 {@code BaseEventListener} 監聽）
     */
    public static final String SAMPLE_DELAY_WORK_QUEUE = "sample.delay.queue";

    /**
     * DelayTaskEnvelope 延遲緩衝佇列（TTL 到期後透過預設 Direct Exchange 轉發至外殼工作佇列）
     */
    public static final String SAMPLE_ENVELOPE_DELAY_TTL_QUEUE = "sample.envelope.delay.ttl.queue";

    /**
     * DelayTaskEnvelope 目標工作佇列（由 {@code RabbitEnvelopeSampleConsumer} 繼承 {@code BaseEventListener} 監聽）
     */
    public static final String SAMPLE_ENVELOPE_DELAY_WORK_QUEUE = "sample.envelope.delay.queue";

    @Bean
    public Declarables sampleBaseEventDelayQueues() {
        return DelayQueueTopology.ttlPair(SAMPLE_DELAY_TTL_QUEUE, SAMPLE_DELAY_WORK_QUEUE);
    }

    @Bean
    public Declarables sampleEnvelopeDelayQueues() {
        return DelayQueueTopology.ttlPair(SAMPLE_ENVELOPE_DELAY_TTL_QUEUE, SAMPLE_ENVELOPE_DELAY_WORK_QUEUE);
    }
}
