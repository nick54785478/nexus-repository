package com.infra.rabbitmq.template;

import com.infra.rabbitmq.config.InfraRabbitProperties;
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
@DisplayName("InfraRabbitTemplate 增強發送模板測試")
class InfraRabbitTemplateTest {

    @Mock
    private RabbitTemplate rabbitTemplate;

    private InfraRabbitProperties properties;
    private InfraRabbitTemplate infraRabbitTemplate;

    @BeforeEach
    void setUp() {
        properties = new InfraRabbitProperties();
        infraRabbitTemplate = new InfraRabbitTemplate(rabbitTemplate, properties);
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    @DisplayName("TTL 模式下自動設定 expiration 屬性並注入 MDC TraceId")
    void testSendDelayedTtlModeWithTraceId() {
        MDC.put("traceId", "rabbit-trace-888");
        properties.setPluginMode(false);

        infraRabbitTemplate.sendDelayed("test.routing.key", "payload-data", 5000L);

        ArgumentCaptor<MessagePostProcessor> captor = ArgumentCaptor.forClass(MessagePostProcessor.class);
        verify(rabbitTemplate, times(1)).convertAndSend(
                eq("test.routing.key"),
                (Object) eq("payload-data"),
                captor.capture()
        );

        Message rawMessage = new Message("payload-data".getBytes(), new MessageProperties());
        Message processedMessage = captor.getValue().postProcessMessage(rawMessage);

        assertNotNull(processedMessage);
        assertEquals("5000", processedMessage.getMessageProperties().getExpiration());
        assertEquals("rabbit-trace-888", processedMessage.getMessageProperties().getHeader(InfraRabbitTemplate.TRACE_HEADER));
        assertNull(processedMessage.getMessageProperties().getHeader("x-delay"));
    }

    @Test
    @DisplayName("Plugin 外掛模式下寫入 x-delay 標頭屬性")
    void testSendDelayedPluginMode() {
        properties.setPluginMode(true);

        infraRabbitTemplate.sendDelayed("plugin.routing.key", "delayed-payload", 10000L);

        ArgumentCaptor<MessagePostProcessor> captor = ArgumentCaptor.forClass(MessagePostProcessor.class);
        verify(rabbitTemplate).convertAndSend(
                eq("plugin.routing.key"),
                (Object) eq("delayed-payload"),
                captor.capture()
        );

        Message rawMessage = new Message("delayed-payload".getBytes(), new MessageProperties());
        Message processedMessage = captor.getValue().postProcessMessage(rawMessage);

        assertNotNull(processedMessage);
        assertEquals(Long.valueOf(10000L), processedMessage.getMessageProperties().getHeader("x-delay"));
        assertNull(processedMessage.getMessageProperties().getExpiration());
        assertNull(processedMessage.getMessageProperties().getHeader(InfraRabbitTemplate.TRACE_HEADER));
    }
}
