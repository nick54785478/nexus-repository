package com.blcpgt.sdk.kafka.infra.adapter;

import com.blcpgt.sdk.kafka.iface.BaseEventHandler;
import com.blcpgt.sdk.kafka.application.port.KafkaMessagePublisher;
import com.blcpgt.sdk.kafka.config.KafkaSdkProperties;
import com.blcpgt.sdk.core.model.BaseEvent;
import com.blcpgt.sdk.kafka.application.contract.EventMessage;
import com.blcpgt.sdk.kafka.infra.adapter.KafkaMessagePublisherImpl;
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
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("KafkaMessagePublisherImpl 單元測試")
class KafkaMessagePublisherImplTest {

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    private KafkaSdkProperties properties;
    private ObjectMapper objectMapper;
    private KafkaMessagePublisherImpl publisher;

    /**
     * 純業務事件：無 eventId / targetId / occurredAt 樣板欄位
     */
    record TestOrderEvent(String orderNo, String detail) implements BaseEvent {
    }

    @BeforeEach
    void setUp() {
        properties = new KafkaSdkProperties();
        objectMapper = JsonMapper.builder().build();
        publisher = new KafkaMessagePublisherImpl(kafkaTemplate, properties, objectMapper);
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    /**
     * Feature: Kafka 事件發布、中繼資料自動聚合與 Jackson JSON 序列化
     * Scenario: 發布純業務 BaseEvent 時自動生成 eventId/eventType/occurredAt/traceId 並轉為 JSON 投遞至 EventHandler
     * Given MDC 已放入 traceId "trace-xyz-777"
     *   And 建立純業務事件 TestOrderEvent("ORD-001", "created")
     * When 呼叫 publisher.publish("order-events", "ORD-001", event)
     * Then 發送至 KafkaTemplate 的 Value 應為合法 JSON 字串，且包含自動生成的 eventId、eventType、targetId、occurredAt、traceId 與 payload
     *   And Record Header 應包含 X-Trace-Id、X-Event-Id 與 X-Event-Type
     *   And 模擬消費端 EventHandler 反序列化 JSON 後應取得完整封裝與業務載荷
     */
    @Test
    @DisplayName("發布純 BaseEvent 時自動聚合中繼資料、以 Jackson 轉 JSON 並可供 EventHandler 解析")
    @SuppressWarnings("unchecked")
    void shouldAggregateMetadataSerializeToJsonAndDeliverToEventHandler() {
        MDC.put("traceId", "trace-xyz-777");
        TestOrderEvent event = new TestOrderEvent("ORD-001", "created");

        RecordMetadata metadata = new RecordMetadata(new TopicPartition("order-events", 1), 0, 10, 0, 0, 0);
        ProducerRecord<String, Object> rawRecord = new ProducerRecord<>("order-events", "ORD-001", "{}");
        SendResult<String, Object> sendResult = new SendResult<>(rawRecord, metadata);
        when(kafkaTemplate.send(any(ProducerRecord.class)))
                .thenReturn(CompletableFuture.completedFuture(sendResult));

        publisher.publish("order-events", "ORD-001", event);

        ArgumentCaptor<ProducerRecord<String, Object>> captor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(kafkaTemplate, times(1)).send(captor.capture());

        ProducerRecord<String, Object> recorded = captor.getValue();
        assertEquals("order-events", recorded.topic());
        assertEquals("ORD-001", recorded.key());
        assertInstanceOf(String.class, recorded.value());

        String jsonPayload = (String) recorded.value();
        EventMessage<TestOrderEvent> parsed = objectMapper.readValue(
                jsonPayload,
                new TypeReference<EventMessage<TestOrderEvent>>() {}
        );

        assertNotNull(parsed.eventId());
        assertEquals("TestOrderEvent", parsed.eventType());
        assertEquals("ORD-001", parsed.targetId());
        assertNotNull(parsed.occurredAt());
        assertEquals("trace-xyz-777", parsed.traceId());
        assertEquals("ORD-001", parsed.payload().orderNo());
        assertEquals("created", parsed.payload().detail());

        // 驗證標準 Headers
        Header traceHeader = recorded.headers().lastHeader(KafkaMessagePublisher.TRACE_HEADER);
        Header eventIdHeader = recorded.headers().lastHeader(KafkaMessagePublisher.EVENT_ID_HEADER);
        Header eventTypeHeader = recorded.headers().lastHeader(KafkaMessagePublisher.EVENT_TYPE_HEADER);
        assertNotNull(traceHeader);
        assertNotNull(eventIdHeader);
        assertNotNull(eventTypeHeader);
        assertEquals("trace-xyz-777", new String(traceHeader.value(), StandardCharsets.UTF_8));
        assertEquals(parsed.eventId(), new String(eventIdHeader.value(), StandardCharsets.UTF_8));
        assertEquals("TestOrderEvent", new String(eventTypeHeader.value(), StandardCharsets.UTF_8));

        // 驗證消費端 BaseEventHandler 可直接透過父類內建 onMessage 反序列化該 JSON 並觸發業務處理
        AtomicReference<EventMessage<TestOrderEvent>> handledRef = new AtomicReference<>();
        BaseEventHandler<TestOrderEvent> handler = new BaseEventHandler<>(objectMapper, TestOrderEvent.class) {
            @Override
            public String getTopic() {
                return "order-events";
            }

            @Override
            protected void handle(EventMessage<TestOrderEvent> message) {
                handledRef.set(message);
            }
        };
        handler.onMessage(jsonPayload, traceHeader.value());
        assertNotNull(handledRef.get());
        assertEquals("ORD-001", handledRef.get().payload().orderNo());
    }

    /**
     * Feature: Kafka 追蹤開關與無分區鍵負載均衡發布
     * Scenario: 當 blcpgt.kafka.trace-enabled=false 且呼叫無 key 重載 publish(topic, event) 時
     * Given properties.setTraceEnabled(false) 且 MDC 存在 traceId
     * When 呼叫 publisher.publish("order-events", event)
     * Then ProducerRecord 的 key 應為 null、Record Header 不包含 X-Trace-Id，且 JSON 內 traceId 與 targetId 均為 null
     */
    @Test
    @DisplayName("當 traceEnabled=false 且未指定 targetId 時，不寫入 X-Trace-Id 並採無分區鍵投遞")
    @SuppressWarnings("unchecked")
    void shouldPublishWithoutKeyAndRespectTraceDisabled() {
        MDC.put("traceId", "should-be-ignored");
        properties.setTraceEnabled(false);
        TestOrderEvent event = new TestOrderEvent("ORD-002", "updated");
        when(kafkaTemplate.send(any(ProducerRecord.class))).thenReturn(new CompletableFuture<>());

        publisher.publish("order-events", event);

        ArgumentCaptor<ProducerRecord<String, Object>> captor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(kafkaTemplate, times(1)).send(captor.capture());

        ProducerRecord<String, Object> recorded = captor.getValue();
        assertEquals("order-events", recorded.topic());
        assertNull(recorded.key());
        assertNull(recorded.headers().lastHeader(KafkaMessagePublisher.TRACE_HEADER));

        EventMessage<TestOrderEvent> parsed = objectMapper.readValue(
                (String) recorded.value(),
                new TypeReference<EventMessage<TestOrderEvent>>() {}
        );
        assertNull(parsed.targetId());
        assertNull(parsed.traceId());
        assertEquals("ORD-002", parsed.payload().orderNo());
    }

    /**
     * Feature: Kafka 事件批次發布
     * Scenario: 批次發布多筆純 BaseEvent（無分區鍵、統一 targetId 與空集合防護）
     * Given 準備多筆 TestOrderEvent 列表
     * When 呼叫 publishAll()
     * Then 應依序為每筆事件生成獨立 eventId 並序列化為 JSON 投遞，且空集合或 null 不觸發發送
     */
    @Test
    @DisplayName("驗證批次發布 BaseEvent（每筆生成獨立 eventId）與空集合防護")
    @SuppressWarnings("unchecked")
    void shouldPublishBatchEventsAndIgnoreEmptyCollections() {
        when(kafkaTemplate.send(any(ProducerRecord.class))).thenReturn(new CompletableFuture<>());

        List<TestOrderEvent> batch1 = List.of(
                new TestOrderEvent("ORD-1", "step-1"),
                new TestOrderEvent("ORD-2", "step-2")
        );
        List<TestOrderEvent> batch2 = List.of(
                new TestOrderEvent("ORD-3", "step-3"),
                new TestOrderEvent("ORD-4", "step-4"),
                new TestOrderEvent("ORD-5", "step-5")
        );

        publisher.publishAll("order-events", batch1);
        publisher.publishAll("order-events", "UNIFIED-KEY", batch2);
        publisher.publishAll("empty.topic", Collections.<TestOrderEvent>emptyList());
        publisher.publishAll("null.topic", "KEY", null);

        ArgumentCaptor<ProducerRecord<String, Object>> captor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(kafkaTemplate, times(5)).send(captor.capture());

        List<ProducerRecord<String, Object>> records = captor.getAllValues();
        assertNull(records.get(0).key());
        assertNull(records.get(1).key());
        assertEquals("UNIFIED-KEY", records.get(2).key());
        assertEquals("UNIFIED-KEY", records.get(3).key());
        assertEquals("UNIFIED-KEY", records.get(4).key());

        String id0 = new String(records.get(0).headers().lastHeader(KafkaMessagePublisher.EVENT_ID_HEADER).value(), StandardCharsets.UTF_8);
        String id1 = new String(records.get(1).headers().lastHeader(KafkaMessagePublisher.EVENT_ID_HEADER).value(), StandardCharsets.UTF_8);
        assertNotEquals(id0, id1, "每筆事件應生成獨立的 eventId");
    }

    /**
     * Feature: Kafka 非同步發送失敗容錯
     * Scenario: Broker 不可用導致非同步 Future 異常完成
     * Given KafkaTemplate 回傳異常完成的 CompletableFuture
     * When 呼叫 publisher.publish("fail-topic", "ORD-ERR", event)
     * Then 不應向上拋出未捕捉異常，由非同步回呼記錄錯誤日誌
     */
    @Test
    @DisplayName("非同步發送失敗時回呼安全記錄錯誤且不阻塞拋錯")
    @SuppressWarnings("unchecked")
    void shouldHandleAsyncFailureGracefully() {
        CompletableFuture<SendResult<String, Object>> failedFuture = new CompletableFuture<>();
        failedFuture.completeExceptionally(new RuntimeException("Kafka Broker Unavailable"));
        when(kafkaTemplate.send(any(ProducerRecord.class))).thenReturn(failedFuture);

        TestOrderEvent event = new TestOrderEvent("ORD-ERR", "fail");
        assertDoesNotThrow(() -> publisher.publish("fail-topic", "ORD-ERR", event));
        verify(kafkaTemplate, times(1)).send(any(ProducerRecord.class));
    }
}
