package com.infra.kafka.template;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.header.Header;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("InfraKafkaTemplate 底層發送模板測試")
class InfraKafkaTemplateTest {

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    private InfraKafkaTemplate infraKafkaTemplate;

    @BeforeEach
    void setUp() {
        infraKafkaTemplate = new InfraKafkaTemplate(kafkaTemplate);
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    @DisplayName("發送訊息時自動將 MDC traceId 注入至 Kafka Record Header")
    void testSendWithTraceIdInMdc() {
        MDC.put("traceId", "trace-xyz-777");

        RecordMetadata metadata = new RecordMetadata(new TopicPartition("order-topic", 1), 0, 10, 0, 0, 0);
        ProducerRecord<String, Object> rawRecord = new ProducerRecord<>("order-topic", "key-1", "payload-1");
        SendResult<String, Object> sendResult = new SendResult<>(rawRecord, metadata);

        when(kafkaTemplate.send(any(ProducerRecord.class)))
                .thenReturn(CompletableFuture.completedFuture(sendResult));

        CompletableFuture<SendResult<String, Object>> future = infraKafkaTemplate.send("order-topic", "key-1", "payload-1");

        assertNotNull(future);
        assertTrue(future.isDone());

        ArgumentCaptor<ProducerRecord<String, Object>> captor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(kafkaTemplate, times(1)).send(captor.capture());

        ProducerRecord<String, Object> captured = captor.getValue();
        assertEquals("order-topic", captured.topic());
        assertEquals("key-1", captured.key());
        assertEquals("payload-1", captured.value());

        Header traceHeader = captured.headers().lastHeader(InfraKafkaTemplate.TRACE_HEADER);
        assertNotNull(traceHeader);
        assertEquals("trace-xyz-777", new String(traceHeader.value(), StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("當 MDC 無 traceId 時，正常發送且不加入追蹤標頭")
    void testSendWithoutTraceId() {
        RecordMetadata metadata = new RecordMetadata(new TopicPartition("event-topic", 0), 0, 0, 0, 0, 0);
        ProducerRecord<String, Object> rawRecord = new ProducerRecord<>("event-topic", null, "data");
        SendResult<String, Object> sendResult = new SendResult<>(rawRecord, metadata);

        when(kafkaTemplate.send(any(ProducerRecord.class)))
                .thenReturn(CompletableFuture.completedFuture(sendResult));

        CompletableFuture<SendResult<String, Object>> future = infraKafkaTemplate.send("event-topic", null, "data");

        assertNotNull(future);
        assertTrue(future.isDone());

        ArgumentCaptor<ProducerRecord<String, Object>> captor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(kafkaTemplate).send(captor.capture());

        Header traceHeader = captor.getValue().headers().lastHeader(InfraKafkaTemplate.TRACE_HEADER);
        assertNull(traceHeader);
    }

    @Test
    @DisplayName("非同步發送異常時回呼正常執行且不拋出受檢異常")
    void testSendWithFailure() {
        CompletableFuture<SendResult<String, Object>> failedFuture = new CompletableFuture<>();
        failedFuture.completeExceptionally(new RuntimeException("Kafka Broker Unavailable"));

        when(kafkaTemplate.send(any(ProducerRecord.class))).thenReturn(failedFuture);

        CompletableFuture<SendResult<String, Object>> future = infraKafkaTemplate.send("fail-topic", "key", "msg");

        assertNotNull(future);
        assertTrue(future.isCompletedExceptionally());
        verify(kafkaTemplate, times(1)).send(any(ProducerRecord.class));
    }
}
