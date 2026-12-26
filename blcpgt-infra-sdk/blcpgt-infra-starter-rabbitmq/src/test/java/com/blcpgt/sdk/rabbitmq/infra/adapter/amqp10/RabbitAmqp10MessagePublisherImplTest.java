package com.blcpgt.sdk.rabbitmq.infra.adapter.amqp10;

import com.blcpgt.sdk.core.constant.TraceConstants;
import com.blcpgt.sdk.core.model.BaseEvent;
import com.blcpgt.sdk.rabbitmq.application.port.RabbitMessagePublisher;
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

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link RabbitAmqp10MessagePublisherImpl} 單元測試
 *
 * @author blcpgt
 * @since 1.0.0
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RabbitAmqp10MessagePublisherImpl (AMQP 1.0 即時發布) 單元測試")
class RabbitAmqp10MessagePublisherImplTest {

    @Mock
    private RabbitAmqpTemplate rabbitAmqpTemplate;

    private RabbitAmqp10MessagePublisherImpl publisher;

    record ReportExportEvent(String reportId) implements BaseEvent {
    }

    @BeforeEach
    void setUp() {
        publisher = new RabbitAmqp10MessagePublisherImpl(rabbitAmqpTemplate);
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    /**
     * Feature: AMQP 1.0 指定 Exchange 與 RoutingKey 非同步即時發布
     * Scenario: 發送至 Topic Exchange 並透傳 MDC traceId 與處理成功確認回呼
     * Given MDC 包含 traceId="trace-amqp10-pub" 且模板回傳 completedFuture(true)
     * When 呼叫 publish("report.topic", "report.export", event)
     * Then 應呼叫三參數 convertAndSend 並寫入 X-Trace-Id="trace-amqp10-pub"
     */
    @Test
    @DisplayName("Feature: AMQP 1.0 即時發布 - Scenario: 指定 Exchange 路由並透傳 MDC traceId")
    void shouldPublishToExchangeViaAmqp10() {
        MDC.put(TraceConstants.MDC_TRACE_ID_KEY, "trace-amqp10-pub");
        ReportExportEvent event = new ReportExportEvent("RPT-001");

        when(rabbitAmqpTemplate.convertAndSend(eq("report.topic"), eq("report.export"), eq((Object) event), any(MessagePostProcessor.class)))
                .thenReturn(CompletableFuture.completedFuture(Boolean.TRUE));

        publisher.publish("report.topic", "report.export", event);

        ArgumentCaptor<MessagePostProcessor> captor = ArgumentCaptor.forClass(MessagePostProcessor.class);
        verify(rabbitAmqpTemplate, times(1))
                .convertAndSend(eq("report.topic"), eq("report.export"), eq((Object) event), captor.capture());

        Message processed = captor.getValue().postProcessMessage(new Message(new byte[0], new MessageProperties()));
        assertEquals("trace-amqp10-pub", processed.getMessageProperties().getHeader(RabbitMessagePublisher.TRACE_HEADER));
    }

    /**
     * Feature: AMQP 1.0 直投佇列與非同步異常容錯
     * Scenario: publishToQueue() 走單參數佇列直投多載，自動生成兜底 traceId 且異常回呼不向上拋錯
     * Given MDC 為空且模板回傳 failedFuture
     * When 呼叫 publishToQueue("report.work.queue", event)
     * Then 不應拋出異常，並自動寫入 32 碼兜底 X-Trace-Id
     */
    @Test
    @DisplayName("Feature: AMQP 1.0 直投佇列 - Scenario: 走佇列直投多載、自動兜底 traceId 與異常容錯")
    void shouldPublishToQueueDirectlyAndHandleAsyncError() {
        ReportExportEvent event = new ReportExportEvent("RPT-002");
        CompletableFuture<Boolean> failed = new CompletableFuture<>();
        failed.completeExceptionally(new RuntimeException("Broker offline"));

        when(rabbitAmqpTemplate.convertAndSend(eq("report.work.queue"), eq((Object) event), any(MessagePostProcessor.class)))
                .thenReturn(failed);

        assertDoesNotThrow(() -> publisher.publishToQueue("report.work.queue", event));

        ArgumentCaptor<MessagePostProcessor> captor = ArgumentCaptor.forClass(MessagePostProcessor.class);
        verify(rabbitAmqpTemplate, times(1))
                .convertAndSend(eq("report.work.queue"), eq((Object) event), captor.capture());

        Message processed = captor.getValue().postProcessMessage(new Message(new byte[0], new MessageProperties()));
        String traceId = processed.getMessageProperties().getHeader(RabbitMessagePublisher.TRACE_HEADER);
        assertNotNull(traceId);
        assertEquals(32, traceId.length());
    }
}
