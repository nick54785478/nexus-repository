package com.blcpgt.sdk.rabbitmq.application.contract;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("DelayTaskEnvelope 延遲任務實體測試")
class DelayTaskEnvelopeTest {

    @Test
    @DisplayName("預設建構子自動生成 taskId 與時間戳")
    void testDefaultConstructor() {
        DelayTaskEnvelope<String> envelope = new DelayTaskEnvelope<>();
        assertNotNull(envelope.getTaskId());
        assertTrue(envelope.getTimestamp() > 0);
        assertNull(envelope.getPayload());
    }

    @Test
    @DisplayName("靜態工廠方法 of 正確建立延遲任務")
    void testOfFactoryMethod() {
        DelayTaskEnvelope<String> envelope = DelayTaskEnvelope.of("OrderAutoCancel", "order-888", 5000L, "trace-555");
        assertNotNull(envelope.getTaskId());
        assertEquals("OrderAutoCancel", envelope.getTaskType());
        assertEquals("order-888", envelope.getPayload());
        assertEquals(5000L, envelope.getDelayMillis());
        assertEquals("trace-555", envelope.getTraceId());
        assertTrue(envelope.getTimestamp() > 0);
    }

    @Test
    @DisplayName("全參建構子與 Getter/Setter 覆蓋")
    void testFullConstructorAndSetters() {
        DelayTaskEnvelope<Integer> envelope = new DelayTaskEnvelope<>(
                "task-001", "Reminder", 3000L, "trace-001", 11223344L, 99
        );
        assertEquals("task-001", envelope.getTaskId());
        assertEquals("Reminder", envelope.getTaskType());
        assertEquals(3000L, envelope.getDelayMillis());
        assertEquals("trace-001", envelope.getTraceId());
        assertEquals(11223344L, envelope.getTimestamp());
        assertEquals(99, envelope.getPayload());

        envelope.setTaskId("task-002");
        envelope.setTaskType("CouponExpire");
        envelope.setDelayMillis(6000L);
        envelope.setTraceId("trace-002");
        envelope.setTimestamp(55667788L);
        envelope.setPayload(200);

        assertEquals("task-002", envelope.getTaskId());
        assertEquals("CouponExpire", envelope.getTaskType());
        assertEquals(6000L, envelope.getDelayMillis());
        assertEquals("trace-002", envelope.getTraceId());
        assertEquals(55667788L, envelope.getTimestamp());
        assertEquals(200, envelope.getPayload());
    }
}
