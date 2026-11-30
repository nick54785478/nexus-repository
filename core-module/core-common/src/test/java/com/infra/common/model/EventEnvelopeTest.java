package com.infra.common.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("EventEnvelope 核心實體測試")
class EventEnvelopeTest {

    @Test
    @DisplayName("預設建構子自動初始化 eventId 與 timestamp")
    void testDefaultConstructor() {
        EventEnvelope<String> envelope = new EventEnvelope<>();
        assertNotNull(envelope.getEventId());
        assertTrue(envelope.getTimestamp() > 0);
        assertNull(envelope.getData());
        assertNull(envelope.getEventType());
        assertNull(envelope.getTraceId());
    }

    @Test
    @DisplayName("靜態工廠方法 of 正確封裝 payload 與屬性")
    void testOfFactoryMethod() {
        EventEnvelope<String> envelope = EventEnvelope.of("OrderCreated", "order-123", "trace-abc");
        assertNotNull(envelope.getEventId());
        assertEquals("OrderCreated", envelope.getEventType());
        assertEquals("order-123", envelope.getData());
        assertEquals("trace-abc", envelope.getTraceId());
        assertTrue(envelope.getTimestamp() > 0);
    }

    @Test
    @DisplayName("全參建構子與 Getter/Setter 正常運作")
    void testFullConstructorAndSetters() {
        EventEnvelope<Integer> envelope = new EventEnvelope<>(
                "custom-id", "UserRegistered", "trace-999", 123456789L, 42
        );
        assertEquals("custom-id", envelope.getEventId());
        assertEquals("UserRegistered", envelope.getEventType());
        assertEquals("trace-999", envelope.getTraceId());
        assertEquals(123456789L, envelope.getTimestamp());
        assertEquals(42, envelope.getData());

        envelope.setEventId("new-id");
        envelope.setEventType("Updated");
        envelope.setTraceId("trace-new");
        envelope.setTimestamp(987654321L);
        envelope.setData(100);

        assertEquals("new-id", envelope.getEventId());
        assertEquals("Updated", envelope.getEventType());
        assertEquals("trace-new", envelope.getTraceId());
        assertEquals(987654321L, envelope.getTimestamp());
        assertEquals(100, envelope.getData());
    }
}
