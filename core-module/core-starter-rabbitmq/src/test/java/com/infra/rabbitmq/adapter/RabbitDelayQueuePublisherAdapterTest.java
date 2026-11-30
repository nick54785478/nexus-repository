package com.infra.rabbitmq.adapter;

import com.infra.common.model.DelayTaskEnvelope;
import com.infra.rabbitmq.config.InfraRabbitProperties;
import com.infra.rabbitmq.template.InfraRabbitTemplate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
@DisplayName("RabbitDelayQueuePublisherAdapter 單元測試")
class RabbitDelayQueuePublisherAdapterTest {

    @Mock
    private RabbitTemplate rabbitTemplate;

    @Test
    @DisplayName("驗證透過 Adapter 發布延遲任務時，正確調用 RabbitTemplate")
    void shouldPublishDelayedTaskSuccessfully() {
        InfraRabbitProperties properties = new InfraRabbitProperties();
        InfraRabbitTemplate infraRabbitTemplate = new InfraRabbitTemplate(rabbitTemplate, properties);
        RabbitDelayQueuePublisherAdapter adapter = new RabbitDelayQueuePublisherAdapter(infraRabbitTemplate);

        DelayTaskEnvelope<String> task = DelayTaskEnvelope.of("CancelOrder", "order-555", 30000L, "trace-abc");

        adapter.publishDelayed("order.delay.queue", task);

        verify(rabbitTemplate, times(1)).convertAndSend(
                eq("order.delay.queue"),
                eq(task),
                any(MessagePostProcessor.class)
        );
    }
}
