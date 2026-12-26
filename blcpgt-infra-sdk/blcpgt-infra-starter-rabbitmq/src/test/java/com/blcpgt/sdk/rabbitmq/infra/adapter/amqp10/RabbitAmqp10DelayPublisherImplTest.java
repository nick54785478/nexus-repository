package com.blcpgt.sdk.rabbitmq.infra.adapter.amqp10;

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
import org.springframework.amqp.rabbitmq.client.RabbitAmqpTemplate;

import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("RabbitAmqp10DelayPublisherImpl (AMQP 1.0 / spring-rabbitmq-client) 單元測試")
class RabbitAmqp10DelayPublisherImplTest {

    @Mock
    private RabbitAmqpTemplate rabbitAmqpTemplate;

    private RabbitSdkProperties properties;
    private RabbitAmqp10DelayPublisherImpl publisher;

    record OrderTimeoutEvent(String orderNo, String reason) implements BaseEvent {
    }

    @BeforeEach
    void setUp() {
        properties = new RabbitSdkProperties();
        properties.setProtocol(RabbitSdkProperties.Protocol.AMQP_1_0);
        publisher = new RabbitAmqp10DelayPublisherImpl(rabbitAmqpTemplate, properties);
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    /**
     * Feature: RabbitMQ AMQP 1.0 TTL + DLX 延遲事件發送
     * Scenario: 預設模式（pluginMode=false）發送實作 BaseEvent 之事件並透傳 MDC traceId
     * Given protocol=AMQP_1_0、pluginMode=false 且 MDC 包含 traceId "trace-amqp10-001"
     *   And 建立實作 BaseEvent 的 OrderTimeoutEvent("ORD-100", "UNPAID")
     * When 呼叫 publishDelayed("delay.ttl.queue", event, 15000L)
     * Then RabbitAmqpTemplate 應收到投遞請求，且 AMQP 訊息設定 expiration="15000" 與 X-Trace-Id="trace-amqp10-001"
     */
    @Test
    @DisplayName("AMQP 1.0 TTL 模式發送 BaseEvent 時，設定 expiration 與 X-Trace-Id 並處理確認回呼")
    void shouldPublishDelayedInTtlModeWithTraceHeader() {
        MDC.put("traceId", "trace-amqp10-001");
        properties.setPluginMode(false);
        OrderTimeoutEvent event = new OrderTimeoutEvent("ORD-100", "UNPAID");

        when(rabbitAmqpTemplate.convertAndSend(eq("delay.ttl.queue"), eq((Object) event), any(MessagePostProcessor.class)))
                .thenReturn(CompletableFuture.completedFuture(Boolean.TRUE));

        publisher.publishDelayed("delay.ttl.queue", event, 15000L);

        ArgumentCaptor<MessagePostProcessor> processorCaptor = ArgumentCaptor.forClass(MessagePostProcessor.class);
        verify(rabbitAmqpTemplate, times(1))
                .convertAndSend(eq("delay.ttl.queue"), eq((Object) event), processorCaptor.capture());

        Message rawMessage = new Message("payload".getBytes(), new MessageProperties());
        Message processed = processorCaptor.getValue().postProcessMessage(rawMessage);

        assertEquals("15000", processed.getMessageProperties().getExpiration());
        assertEquals("trace-amqp10-001", processed.getMessageProperties().getHeader(RabbitDelayPublisher.TRACE_HEADER));
        assertNull(processed.getMessageProperties().getHeader("x-delay"));
    }

    /**
     * Feature: RabbitMQ AMQP 1.0 插件延遲模式與 DelayTaskEnvelope TraceId 退避透傳
     * Scenario: 當 MDC 為空但 DelayTaskEnvelope 帶有 traceId 時，沿用外殼 traceId 寫入 AMQP 標頭
     * Given pluginMode=true、MDC 為空且建立 traceId="t-1"、delayMillis=30000L 之 DelayTaskEnvelope
     * When 呼叫 publishDelayed("delay.plugin.queue", envelope)
     * Then AMQP 訊息標頭應設定 x-delay=30000L、X-Trace-Id="t-1" 且不設定 expiration
     */
    @Test
    @DisplayName("AMQP 1.0 Plugin 模式透過 DelayTaskEnvelope 發布且 MDC 為空時，沿用外殼 traceId 並設定 x-delay")
    void shouldPublishDelayTaskEnvelopeInPluginMode() {
        properties.setPluginMode(true);
        DelayTaskEnvelope<String> envelope = DelayTaskEnvelope.of("ORDER_TIMEOUT", "ORD-999", 30000L, "t-1");

        when(rabbitAmqpTemplate.convertAndSend(eq("delay.plugin.queue"), eq((Object) envelope), any(MessagePostProcessor.class)))
                .thenReturn(CompletableFuture.completedFuture(Boolean.FALSE));

        publisher.publishDelayed("delay.plugin.queue", envelope);

        ArgumentCaptor<MessagePostProcessor> processorCaptor = ArgumentCaptor.forClass(MessagePostProcessor.class);
        verify(rabbitAmqpTemplate, times(1))
                .convertAndSend(eq("delay.plugin.queue"), eq((Object) envelope), processorCaptor.capture());

        Message rawMessage = new Message(new byte[0], new MessageProperties());
        Message processed = processorCaptor.getValue().postProcessMessage(rawMessage);

        assertEquals(30000L, (Long) processed.getMessageProperties().getHeader("x-delay"));
        assertNull(processed.getMessageProperties().getExpiration());
        assertEquals("t-1", processed.getMessageProperties().getHeader(RabbitDelayPublisher.TRACE_HEADER));
    }

    /**
     * Feature: RabbitMQ AMQP 1.0 TraceId 無上下文時自動兜底生成
     * Scenario: 當 MDC 與 DelayTaskEnvelope 皆無 traceId 時，自動產生 32 碼 UUID 並同步回填至外殼與標頭
     * Given MDC 為空且建立 traceId=null 的 DelayTaskEnvelope
     * When 呼叫 publishDelayed("delay.ttl.queue", envelope)
     * Then AMQP 標頭 X-Trace-Id 與 envelope.getTraceId() 皆應為相同的非空 32 碼追蹤碼
     */
    @Test
    @DisplayName("AMQP 1.0 在 MDC 與外殼皆無 traceId 時，自動生成 UUID 並同步回填標頭與外殼")
    void shouldGenerateFallbackTraceIdAndSyncEnvelopeWhenEmpty() {
        DelayTaskEnvelope<String> envelope = DelayTaskEnvelope.of("ORDER_TIMEOUT", "ORD-888", 5000L, null);

        when(rabbitAmqpTemplate.convertAndSend(eq("delay.ttl.queue"), eq((Object) envelope), any(MessagePostProcessor.class)))
                .thenReturn(CompletableFuture.completedFuture(Boolean.TRUE));

        publisher.publishDelayed("delay.ttl.queue", envelope);

        ArgumentCaptor<MessagePostProcessor> processorCaptor = ArgumentCaptor.forClass(MessagePostProcessor.class);
        verify(rabbitAmqpTemplate, times(1))
                .convertAndSend(eq("delay.ttl.queue"), eq((Object) envelope), processorCaptor.capture());

        Message processed = processorCaptor.getValue().postProcessMessage(new Message(new byte[0], new MessageProperties()));
        String headerTraceId = processed.getMessageProperties().getHeader(RabbitDelayPublisher.TRACE_HEADER);

        assertNotNull(headerTraceId);
        assertEquals(32, headerTraceId.length());
        assertEquals(headerTraceId, envelope.getTraceId());
    }

    /**
     * Feature: RabbitMQ AMQP 1.0 非同步失敗容錯與空值防護
     * Scenario: 當非同步 CompletableFuture 異常完成時安全記錄日誌不向上拋錯，且 null 事件快速失敗
     * Given RabbitAmqpTemplate 回傳異常完成的 CompletableFuture
     * When 呼叫 publishDelayed("fail.queue", event, 5000L)
     * Then 不應阻塞或拋出未捕捉異常；傳入 null 事件時應拋出 NullPointerException
     */
    @Test
    @DisplayName("AMQP 1.0 非同步失敗回呼安全容錯，傳入 null 事件快速失敗")
    void shouldHandleAsyncFailureGracefullyAndRejectNullEvent() {
        CompletableFuture<Boolean> failedFuture = new CompletableFuture<>();
        failedFuture.completeExceptionally(new RuntimeException("AMQP 1.0 Broker Unavailable"));
        OrderTimeoutEvent event = new OrderTimeoutEvent("ORD-ERR", "FAIL");

        when(rabbitAmqpTemplate.convertAndSend(eq("fail.queue"), eq((Object) event), any(MessagePostProcessor.class)))
                .thenReturn(failedFuture);

        assertDoesNotThrow(() -> publisher.publishDelayed("fail.queue", event, 5000L));
        assertThrows(NullPointerException.class,
                () -> publisher.publishDelayed("fail.queue", (OrderTimeoutEvent) null, 1000L));
    }
}
