package com.blcpgt.sdk.kafka.application.contract;

import com.blcpgt.sdk.core.model.BaseEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("BaseEvent 與 EventMessage 契約單元測試")
class BaseEventTest {

    /**
     * 純業務事件（無須重複定義 eventId、targetId、occurredAt）
     */
    record UserRegisteredEvent(String userId, String email) implements BaseEvent {
    }

    /**
     * Feature: BaseEvent 純業務標記契約與 EventMessage (Record) 自動聚合
     * Scenario: 下游服務使用純淨 Java Record 實作 BaseEvent 並由 EventMessage 自動補齊中繼資料
     * Given 建立僅含業務欄位的 UserRegisteredEvent("USR-888", "test@example.com")
     * When 透過 EventMessage.of("USR-888", "trace-001", event) 進行聚合
     * Then 應自動產生非空 eventId、eventType="UserRegisteredEvent"、occurredAt、targetId 與 traceId
     *   And 透過 Jackson 3 序列化與反序列化往返後所有欄位應完整保留且符合 Record 值相等性
     */
    @Test
    @DisplayName("驗證純淨 BaseEvent 實作可由 EventMessage Record 自動聚合中繼資料並完成 Jackson 往返")
    void shouldAggregateMetadataAndRoundTripJson() {
        UserRegisteredEvent event = new UserRegisteredEvent("USR-888", "test@example.com");
        EventMessage<UserRegisteredEvent> message = EventMessage.of("USR-888", "trace-001", event);

        assertNotNull(message.eventId(), "eventId 應自動生成");
        assertEquals("UserRegisteredEvent", message.eventType());
        assertEquals("USR-888", message.targetId());
        assertEquals("trace-001", message.traceId());
        assertNotNull(message.occurredAt(), "occurredAt 應自動生成");
        assertTrue(message.occurredAt().isBefore(Instant.now().plusSeconds(1)));
        assertEquals(event, message.payload());

        ObjectMapper objectMapper = JsonMapper.builder().build();
        String json = objectMapper.writeValueAsString(message);
        assertTrue(json.contains("\"eventId\""));
        assertTrue(json.contains("\"eventType\":\"UserRegisteredEvent\""));
        assertTrue(json.contains("\"email\":\"test@example.com\""));

        EventMessage<UserRegisteredEvent> restored = objectMapper.readValue(
                json,
                new TypeReference<EventMessage<UserRegisteredEvent>>() {}
        );
        assertEquals(message, restored, "Record 值相等性應完全一致");
    }

    /**
     * Feature: EventMessage 空值防護
     * Scenario: 當傳入 null 事件載荷時立即快速失敗
     * Given payload 為 null
     * When 呼叫 EventMessage.of("USR-888", null, null)
     * Then 應拋出 NullPointerException
     */
    @Test
    @DisplayName("當事件載荷為 null 時應拋出 NullPointerException")
    void shouldRejectNullPayload() {
        assertThrows(NullPointerException.class, () -> EventMessage.of("USR-888", null, null));
    }
}
