package com.infra.rabbitmq.infrastructure.adapter;

import com.blcpgt.sdk.rabbitmq.application.contract.DelayTaskEnvelope;
import com.blcpgt.sdk.rabbitmq.application.port.RabbitDelayPublisher;
import com.blcpgt.sdk.rabbitmq.config.RabbitSdkProperties;
import com.infra.rabbitmq.application.contract.DelaySampleTriggeredEvent;
import com.infra.rabbitmq.config.RabbitSampleTopologyConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

/**
 * RabbitMQ 延遲範例發布適配器單元測試 (Outbound Adapter Tests)
 * <p>
 * 驗證基礎設施適配器正確將應用層出站埠合約轉接至 {@link RabbitDelayPublisher} SDK。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RabbitDelaySamplePublisherAdapter Outbound Adapter 單元測試")
class RabbitDelaySamplePublisherAdapterTest {

    @Mock
    private RabbitDelayPublisher rabbitDelayPublisher;

    private RabbitSdkProperties properties;
    private RabbitDelaySamplePublisherAdapter adapter;

    @BeforeEach
    void setUp() {
        properties = new RabbitSdkProperties();
        adapter = new RabbitDelaySamplePublisherAdapter(rabbitDelayPublisher, properties);
    }

    /**
     * Feature: Outbound Adapter 直接轉發 BaseEvent 至 RabbitMQ SDK
     * Scenario: 呼叫 publishEvent() 時將事件與延遲毫秒轉交至 SAMPLE_DELAY_TTL_QUEUE
     * Given 預設協議為 AMQP_0_9_1 且建立 DelaySampleTriggeredEvent 事件
     * When 呼叫 adapter.publishEvent(event, 5000L)
     * Then 應呼叫 RabbitDelayPublisher.publishDelayed(SAMPLE_DELAY_TTL_QUEUE, event, 5000L)
     *   And getActiveProtocol() 回傳 "AMQP_0_9_1"、getTargetQueue() 回傳 "sample.delay.ttl.queue"
     */
    @Test
    @DisplayName("Feature: Outbound Adapter - Scenario: 正確轉發 BaseEvent 至 RabbitDelayPublisher")
    void shouldForwardBaseEventToRabbitDelayPublisher() {
        // Given
        DelaySampleTriggeredEvent event = new DelaySampleTriggeredEvent(
                "ORD-ADAPTER-01", "Adapter 直接投遞測試", 5L, 1700000000000L
        );

        // When
        adapter.publishEvent(event, 5000L);

        // Then
        verify(rabbitDelayPublisher).publishDelayed(
                eq(RabbitSampleTopologyConfig.SAMPLE_DELAY_TTL_QUEUE),
                eq(event),
                eq(5000L)
        );
        assertThat(adapter.getActiveProtocol()).isEqualTo("AMQP_0_9_1");
        assertThat(adapter.getTargetQueue()).isEqualTo(RabbitSampleTopologyConfig.SAMPLE_DELAY_TTL_QUEUE);
    }

    /**
     * Feature: Outbound Adapter 封裝 DelayTaskEnvelope 並轉發至 RabbitMQ SDK
     * Scenario: 呼叫 publishEnvelope() 時包裝為 DelayTaskEnvelope 並保留 traceId 與延遲時間
     * Given 協議切換為 AMQP_1_0 且傳入 taskType="DELAY_SAMPLE_TASK" 與 traceId="trace-adapter-01"
     * When 呼叫 adapter.publishEnvelope()
     * Then 應建立對應 DelayTaskEnvelope 並呼叫 RabbitDelayPublisher.publishDelayed(queue, envelope)
     *   And getActiveProtocol() 回傳 "AMQP_1_0"
     */
    @Test
    @DisplayName("Feature: Outbound Adapter - Scenario: 正確封裝 DelayTaskEnvelope 並轉發至 RabbitDelayPublisher")
    @SuppressWarnings("unchecked")
    void shouldWrapAndForwardDelayTaskEnvelopeToRabbitDelayPublisher() {
        // Given
        properties.setProtocol(RabbitSdkProperties.Protocol.AMQP_1_0);
        DelaySampleTriggeredEvent event = new DelaySampleTriggeredEvent(
                "ORD-ADAPTER-02", "Adapter 外殼投遞測試", 10L, 1700000000000L
        );

        // When
        adapter.publishEnvelope("DELAY_SAMPLE_TASK", event, 10000L, "trace-adapter-01");

        // Then
        ArgumentCaptor<DelayTaskEnvelope<DelaySampleTriggeredEvent>> captor =
                ArgumentCaptor.forClass(DelayTaskEnvelope.class);
        verify(rabbitDelayPublisher).publishDelayed(
                eq(RabbitSampleTopologyConfig.SAMPLE_ENVELOPE_DELAY_TTL_QUEUE),
                captor.capture()
        );
        DelayTaskEnvelope<DelaySampleTriggeredEvent> captured = captor.getValue();
        assertThat(captured.getTaskType()).isEqualTo("DELAY_SAMPLE_TASK");
        assertThat(captured.getPayload()).isSameAs(event);
        assertThat(captured.getDelayMillis()).isEqualTo(10000L);
        assertThat(captured.getTraceId()).isEqualTo("trace-adapter-01");
        assertThat(adapter.getActiveProtocol()).isEqualTo("AMQP_1_0");
    }
}
