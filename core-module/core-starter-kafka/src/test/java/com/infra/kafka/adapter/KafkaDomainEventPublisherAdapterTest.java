package com.infra.kafka.adapter;

import com.infra.common.model.BaseEvent;
import com.infra.kafka.template.InfraKafkaTemplate;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("KafkaDomainEventPublisherAdapter 領域事件發布單元測試")
class KafkaDomainEventPublisherAdapterTest {

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    static class OrderCreatedEvent extends BaseEvent {
        private final BigDecimal amount;

        public OrderCreatedEvent(String orderId, BigDecimal amount) {
            super(orderId);
            this.amount = amount;
        }

        public BigDecimal getAmount() {
            return amount;
        }
    }

    @Test
    @DisplayName("驗證發布單筆 BaseEvent 時，自動提取 targetId 作為 Kafka Partition Key")
    void shouldPublishDomainEventAndAutoExtractPartitionKey() {
        when(kafkaTemplate.send(any(ProducerRecord.class))).thenReturn(new CompletableFuture<>());

        InfraKafkaTemplate infraKafkaTemplate = new InfraKafkaTemplate(kafkaTemplate);
        KafkaDomainEventPublisherAdapter adapter = new KafkaDomainEventPublisherAdapter(infraKafkaTemplate);

        String topic = "order.events";
        String orderId = "ORD-20261128-001";
        OrderCreatedEvent event = new OrderCreatedEvent(orderId, new BigDecimal("199.99"));

        adapter.publish(topic, event);

        ArgumentCaptor<ProducerRecord<String, Object>> captor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(kafkaTemplate, times(1)).send(captor.capture());

        ProducerRecord<String, Object> recorded = captor.getValue();
        assertEquals(topic, recorded.topic());
        assertEquals(orderId, recorded.key(), "應自動將 targetId (orderId) 做為分區鍵");
        assertEquals(event, recorded.value());
        assertNotNull(event.getEventId(), "應自帶 UUID eventId");
        assertNotNull(event.getOccurredAt(), "應自帶 occurredAt 時間戳");
    }

    @Test
    @DisplayName("驗證批次多任務發布領域事件列表")
    void shouldPublishBatchDomainEvents() {
        when(kafkaTemplate.send(any(ProducerRecord.class))).thenReturn(new CompletableFuture<>());

        InfraKafkaTemplate infraKafkaTemplate = new InfraKafkaTemplate(kafkaTemplate);
        KafkaDomainEventPublisherAdapter adapter = new KafkaDomainEventPublisherAdapter(infraKafkaTemplate);

        String topic = "order.events";
        List<OrderCreatedEvent> events = List.of(
                new OrderCreatedEvent("ORD-001", new BigDecimal("100.00")),
                new OrderCreatedEvent("ORD-002", new BigDecimal("200.00")),
                new OrderCreatedEvent("ORD-003", new BigDecimal("300.00"))
        );

        adapter.publishAll(topic, events);

        verify(kafkaTemplate, times(3)).send(any(ProducerRecord.class));
    }
}
