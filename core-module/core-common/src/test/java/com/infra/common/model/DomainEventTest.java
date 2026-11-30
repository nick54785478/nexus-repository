package com.infra.common.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("DomainEvent 與 BaseEvent 單元測試")
class DomainEventTest {

    static class UserRegisteredEvent extends BaseEvent {
        private final String email;

        public UserRegisteredEvent(String userId, String email) {
            super(userId);
            this.email = email;
        }

        public String getEmail() {
            return email;
        }
    }

    @Test
    @DisplayName("驗證 BaseEvent 自動生成 eventId 與 occurredAt")
    void shouldInitializeBaseEventFields() {
        String userId = "USR-888";
        UserRegisteredEvent event = new UserRegisteredEvent(userId, "test@example.com");

        assertNotNull(event.getEventId(), "eventId 不得為空");
        assertEquals(userId, event.getTargetId(), "targetId 應正確對應");
        assertNotNull(event.getOccurredAt(), "occurredAt 應自動填入");
        assertTrue(event.getOccurredAt().isBefore(Instant.now().plusSeconds(1)));
        assertEquals("test@example.com", event.getEmail());
    }
}
