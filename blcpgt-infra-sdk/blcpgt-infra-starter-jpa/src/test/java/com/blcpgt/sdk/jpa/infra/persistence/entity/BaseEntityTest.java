package com.blcpgt.sdk.jpa.infra.persistence.entity;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("BaseEntity 審計實體基類單元測試")
class BaseEntityTest {

    static class SampleEntity extends BaseEntity {
        private String name;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }
    }

    @Test
    @DisplayName("驗證 BaseEntity 欄位存取與版本預設值")
    void shouldSetAndGetAuditFields() {
        SampleEntity entity = new SampleEntity();
        entity.setId(100L);
        entity.setName("Test");
        entity.setCreatedBy("admin");
        entity.setUpdatedBy("editor");
        LocalDateTime now = LocalDateTime.now();
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        entity.setVersion(1);

        assertEquals(100L, entity.getId());
        assertEquals("Test", entity.getName());
        assertEquals("admin", entity.getCreatedBy());
        assertEquals("editor", entity.getUpdatedBy());
        assertEquals(now, entity.getCreatedAt());
        assertEquals(now, entity.getUpdatedAt());
        assertEquals(1, entity.getVersion());
    }
}
