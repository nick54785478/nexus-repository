package com.blcpgt.sdk.rabbitmq.infra.adapter.amqp091;

import com.blcpgt.sdk.core.model.BaseEvent;
import com.blcpgt.sdk.rabbitmq.application.contract.DelayTaskEnvelope;
import com.blcpgt.sdk.rabbitmq.application.port.RabbitDelayPublisher;
import com.blcpgt.sdk.rabbitmq.config.RabbitSdkProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("RabbitDelayPublisherImpl 單元測試")
class RabbitDelayPublisherImplTest {

    @Mock
    private RabbitTemplate rabbitTemplate;

    private RabbitSdkProperties properties;
    private RabbitDelayPublisherImpl publisher;

    record OrderTimeoutEvent(String orderNo, String reason) implements BaseEvent {
    }

    @BeforeEach
    void setUp() {
        properties = new RabbitSdkProperties();
        publisher = new RabbitDelayPublisherImpl(rabbitTemplate, properties);
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    /**
     * Feature: RabbitMQ TTL + DLX 延遲事件發送
     * Scenario: 預設模式（pluginMode=false）發送實作 BaseEvent 之事件並透傳 MDC traceId
     * Given pluginMode=false 且 MDC 包含 traceId "trace-rmq-001"
     *   And 建立實作 BaseEvent 的 OrderTimeoutEvent("ORD-001", "UNPAID")
     * When 呼叫 publishDelayed("delay.ttl.queue", event, 15000L)
     * Then AMQP 訊息應設定 expiration="15000" 與 Header X-Trace-Id="trace-rmq-001"
     */
    @Test
    @DisplayName("TTL 模式發送 BaseEvent 延遲事件時，設定 expiration 與 X-Trace-Id 標頭")
    void shouldPublishDelayedInTtlModeWithTraceHeader() {
        MDC.put("traceId", "trace-rmq-001");
        properties.setPluginMode(false);
        OrderTimeoutEvent event = new OrderTimeoutEvent("ORD-001", "UNPAID");

        publisher.publishDelayed("delay.ttl.queue", event, 15000L);

        ArgumentCaptor<MessagePostProcessor> processorCaptor = ArgumentCaptor.forClass(MessagePostProcessor.class);
        verify(rabbitTemplate, times(1))
                .convertAndSend(eq("delay.ttl.queue"), eq((Object) event), processorCaptor.capture());

        Message rawMessage = new Message("payload".getBytes(), new MessageProperties());
        Message processed = processorCaptor.getValue().postProcessMessage(rawMessage);

        assertEquals("15000", processed.getMessageProperties().getExpiration());
        assertEquals("trace-rmq-001", processed.getMessageProperties().getHeader(RabbitDelayPublisher.TRACE_HEADER));
        assertNull(processed.getMessageProperties().getHeader("x-delay"));
    }

    /**
     * Feature: RabbitMQ 插件延遲模式與 DelayTaskEnvelope TraceId 退避透傳
     * Scenario: 當 MDC 為空但 DelayTaskEnvelope 帶有 traceId 時，沿用外殼 traceId 寫入 AMQP 標頭
     * Given pluginMode=true、MDC 為空且建立 traceId="t-1"、delayMillis=30000L 之 DelayTaskEnvelope
     * When 呼叫 publishDelayed("delay.plugin.queue", envelope)
     * Then AMQP 訊息標頭應設定 x-delay=30000L、X-Trace-Id="t-1" 且不設定 expiration
     */
    @Test
    @DisplayName("Plugin 模式透過 DelayTaskEnvelope 發布且 MDC 為空時，沿用外殼 traceId 並設定 x-delay")
    void shouldPublishDelayTaskEnvelopeInPluginMode() {
        properties.setPluginMode(true);
        DelayTaskEnvelope<String> envelope = DelayTaskEnvelope.of("ORDER_TIMEOUT", "ORD-999", 30000L, "t-1");

        publisher.publishDelayed("delay.plugin.queue", envelope);

        ArgumentCaptor<MessagePostProcessor> processorCaptor = ArgumentCaptor.forClass(MessagePostProcessor.class);
        verify(rabbitTemplate, times(1))
                .convertAndSend(eq("delay.plugin.queue"), eq((Object) envelope), processorCaptor.capture());

        Message rawMessage = new Message(new byte[0], new MessageProperties());
        Message processed = processorCaptor.getValue().postProcessMessage(rawMessage);

        assertEquals(30000L, (Long) processed.getMessageProperties().getHeader("x-delay"));
        assertNull(processed.getMessageProperties().getExpiration());
        assertEquals("t-1", processed.getMessageProperties().getHeader(RabbitDelayPublisher.TRACE_HEADER));
    }

    /**
     * Feature: RabbitMQ TraceId 無上下文時自動兜底生成
     * Scenario: 當 MDC 為空且事件非 DelayTaskEnvelope 時，自動產生 32 碼 UUID 寫入 X-Trace-Id 標頭
     * Given MDC 為空且建立純業務事件 OrderTimeoutEvent
     * When 呼叫 publishDelayed("delay.ttl.queue", event, 5000L)
     * Then AMQP 訊息標頭 X-Trace-Id 應自動填入非空 32 碼追蹤碼
     */
    @Test
    @DisplayName("MDC 與事件皆無 traceId 時，自動生成 32 碼 UUID 作為 X-Trace-Id 兜底")
    void shouldGenerateFallbackTraceIdWhenMdcIsEmpty() {
        OrderTimeoutEvent event = new OrderTimeoutEvent("ORD-002", "SCHEDULER");

        publisher.publishDelayed("delay.ttl.queue", event, 5000L);

        ArgumentCaptor<MessagePostProcessor> processorCaptor = ArgumentCaptor.forClass(MessagePostProcessor.class);
        verify(rabbitTemplate, times(1))
                .convertAndSend(eq("delay.ttl.queue"), eq((Object) event), processorCaptor.capture());

        Message processed = processorCaptor.getValue().postProcessMessage(new Message(new byte[0], new MessageProperties()));
        String generatedTraceId = processed.getMessageProperties().getHeader(RabbitDelayPublisher.TRACE_HEADER);

        assertNotNull(generatedTraceId);
        assertEquals(32, generatedTraceId.length());
    }

    /**
     * Feature: DelayTaskEnvelope 空值防護與核心事件空值防護
     * Scenario: 傳入 null DelayTaskEnvelope 時直接略過，傳入 null BaseEvent 時拋出 NullPointerException
     * Given taskEnvelope 為 null
     * When 呼叫 publishDelayed("delay.queue", null)
     * Then 不應呼叫 RabbitTemplate；直接呼叫 publishDelayed("delay.queue", null, 1000L) 應拋出 NullPointerException
     */
    @Test
    @DisplayName("傳入 null DelayTaskEnvelope 安全略過，傳入 null BaseEvent 快速失敗")
    void shouldIgnoreNullEnvelopeAndRejectNullEvent() {
        publisher.publishDelayed("delay.queue", (DelayTaskEnvelope<String>) null);
        verifyNoInteractions(rabbitTemplate);

        assertThrows(NullPointerException.class,
                () -> publisher.publishDelayed("delay.queue", (OrderTimeoutEvent) null, 1000L));
    }
}
