package com.blcpgt.sdk.rabbitmq.infra.adapter.amqp091;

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
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * {@link RabbitMessagePublisherImpl} 單元測試
 *
 * @author blcpgt
 * @since 1.0.0
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RabbitMessagePublisherImpl (AMQP 0.9.1 即時發布) 單元測試")
class RabbitMessagePublisherImplTest {

    @Mock
    private RabbitTemplate rabbitTemplate;

    private RabbitMessagePublisherImpl publisher;

    record MailNotifyEvent(String recipient, String subject) implements BaseEvent {
    }

    @BeforeEach
    void setUp() {
        publisher = new RabbitMessagePublisherImpl(rabbitTemplate);
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    /**
     * Feature: AMQP 0.9.1 即時路由發布並透傳 MDC traceId
     * Scenario: 指定 Exchange 與 RoutingKey 發布事件，附帶 X-Trace-Id 標頭
     * Given MDC 包含 traceId="trace-pub-001"
     * When 呼叫 publish("notify.topic", "notify.mail", event)
     * Then RabbitTemplate 應以指定 Exchange/RoutingKey 發送且寫入 X-Trace-Id="trace-pub-001"
     */
    @Test
    @DisplayName("Feature: AMQP 0.9.1 即時發布 - Scenario: 指定 Exchange 與 RoutingKey 並透傳 MDC traceId")
    void shouldPublishToExchangeWithMdcTraceHeader() {
        MDC.put(TraceConstants.MDC_TRACE_ID_KEY, "trace-pub-001");
        MailNotifyEvent event = new MailNotifyEvent("a@b.com", "歡迎加入");

        publisher.publish("notify.topic", "notify.mail", event);

        ArgumentCaptor<MessagePostProcessor> captor = ArgumentCaptor.forClass(MessagePostProcessor.class);
        verify(rabbitTemplate, times(1))
                .convertAndSend(eq("notify.topic"), eq("notify.mail"), eq((Object) event), captor.capture());

        Message processed = captor.getValue().postProcessMessage(new Message(new byte[0], new MessageProperties()));
        assertEquals("trace-pub-001", processed.getMessageProperties().getHeader(RabbitMessagePublisher.TRACE_HEADER));
    }

    /**
     * Feature: AMQP 0.9.1 直投佇列與無 MDC 兜底追蹤碼
     * Scenario: 透過 publishToQueue() 直投佇列且 MDC 為空時，使用預設 Exchange 並自動生成 32 碼追蹤碼
     * Given MDC 為空
     * When 呼叫 publishToQueue("mail.work.queue", event)
     * Then RabbitTemplate 應以 exchange=""、routingKey="mail.work.queue" 發送並附帶 32 碼 X-Trace-Id
     */
    @Test
    @DisplayName("Feature: AMQP 0.9.1 直投佇列 - Scenario: publishToQueue 預設空 Exchange 並自動生成兜底 traceId")
    void shouldPublishToQueueDirectlyWithFallbackTraceId() {
        MailNotifyEvent event = new MailNotifyEvent("b@c.com", "帳單通知");

        publisher.publishToQueue("mail.work.queue", event);

        ArgumentCaptor<MessagePostProcessor> captor = ArgumentCaptor.forClass(MessagePostProcessor.class);
        verify(rabbitTemplate, times(1))
                .convertAndSend(eq(""), eq("mail.work.queue"), eq((Object) event), captor.capture());

        Message processed = captor.getValue().postProcessMessage(new Message(new byte[0], new MessageProperties()));
        String traceId = processed.getMessageProperties().getHeader(RabbitMessagePublisher.TRACE_HEADER);
        assertNotNull(traceId);
        assertEquals(32, traceId.length());

        assertThrows(NullPointerException.class, () -> publisher.publish("ex", null, event));
        assertThrows(NullPointerException.class, () -> publisher.publish("ex", "rk", null));
    }
}
