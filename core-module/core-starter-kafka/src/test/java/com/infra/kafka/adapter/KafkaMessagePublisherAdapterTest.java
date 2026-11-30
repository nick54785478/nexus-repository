package com.infra.kafka.adapter;

import com.infra.kafka.template.InfraKafkaTemplate;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;

import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("KafkaMessagePublisherAdapter 通用訊息發布單元測試")
class KafkaMessagePublisherAdapterTest {

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    @Test
    @DisplayName("驗證透過 Adapter 發布單筆帶 Key 的常規訊息")
    void shouldPublishMessageWithKey() {
        when(kafkaTemplate.send(any(ProducerRecord.class))).thenReturn(new CompletableFuture<>());

        InfraKafkaTemplate infraKafkaTemplate = new InfraKafkaTemplate(kafkaTemplate);
        KafkaMessagePublisherAdapter adapter = new KafkaMessagePublisherAdapter(infraKafkaTemplate);

        String topic = "system.notice";
        String key = "notice-001";
        String payload = "System will maintain at 00:00";

        adapter.publish(topic, key, payload);

        ArgumentCaptor<ProducerRecord<String, Object>> captor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(kafkaTemplate, times(1)).send(captor.capture());

        ProducerRecord<String, Object> recorded = captor.getValue();
        assertEquals(topic, recorded.topic());
        assertEquals(key, recorded.key());
        assertEquals(payload, recorded.value());
    }

    @Test
    @DisplayName("驗證透過 Adapter 發布單筆無 Key 的常規訊息")
    void shouldPublishMessageWithoutKey() {
        when(kafkaTemplate.send(any(ProducerRecord.class))).thenReturn(new CompletableFuture<>());

        InfraKafkaTemplate infraKafkaTemplate = new InfraKafkaTemplate(kafkaTemplate);
        KafkaMessagePublisherAdapter adapter = new KafkaMessagePublisherAdapter(infraKafkaTemplate);

        String topic = "log.events";
        String payload = "Simple audit log entry";

        adapter.publish(topic, payload);

        ArgumentCaptor<ProducerRecord<String, Object>> captor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(kafkaTemplate, times(1)).send(captor.capture());

        ProducerRecord<String, Object> recorded = captor.getValue();
        assertEquals(topic, recorded.topic());
        assertNull(recorded.key());
        assertEquals(payload, recorded.value());
    }

    @Test
    @DisplayName("驗證多任務批次發布無 Key 常規訊息")
    void shouldPublishBatchMessagesWithoutKey() {
        when(kafkaTemplate.send(any(ProducerRecord.class))).thenReturn(new CompletableFuture<>());

        InfraKafkaTemplate infraKafkaTemplate = new InfraKafkaTemplate(kafkaTemplate);
        KafkaMessagePublisherAdapter adapter = new KafkaMessagePublisherAdapter(infraKafkaTemplate);

        String topic = "log.events";
        List<String> logs = List.of("log-1", "log-2", "log-3");

        adapter.publishAll(topic, logs);

        verify(kafkaTemplate, times(3)).send(any(ProducerRecord.class));
    }

    @Test
    @DisplayName("驗證多任務批次發布帶統一 Key 常規訊息")
    void shouldPublishBatchMessagesWithKey() {
        when(kafkaTemplate.send(any(ProducerRecord.class))).thenReturn(new CompletableFuture<>());

        InfraKafkaTemplate infraKafkaTemplate = new InfraKafkaTemplate(kafkaTemplate);
        KafkaMessagePublisherAdapter adapter = new KafkaMessagePublisherAdapter(infraKafkaTemplate);

        String topic = "user.activity";
        String userId = "user-123";
        List<String> activities = List.of("login", "view_cart", "checkout");

        adapter.publishAll(topic, userId, activities);

        verify(kafkaTemplate, times(3)).send(any(ProducerRecord.class));
    }
}
