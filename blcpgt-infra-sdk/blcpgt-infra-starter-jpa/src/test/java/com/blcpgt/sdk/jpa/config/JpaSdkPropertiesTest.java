package com.blcpgt.sdk.jpa.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("JpaSdkProperties 配置屬性測試")
class JpaSdkPropertiesTest {

    @Test
    @DisplayName("預設值與 Getter/Setter 覆蓋驗證")
    void shouldBindDefaultsAndOverrides() {
        JpaSdkProperties properties = new JpaSdkProperties();
        assertTrue(properties.isEnabled());
        assertTrue(properties.getAudit().isEnabled());
        assertEquals("SYSTEM", properties.getAudit().getDefaultUser());

        properties.setEnabled(false);
        properties.getAudit().setEnabled(false);
        properties.getAudit().setDefaultUser("BATCH_JOB");

        assertFalse(properties.isEnabled());
        assertFalse(properties.getAudit().isEnabled());
        assertEquals("BATCH_JOB", properties.getAudit().getDefaultUser());
    }
}
