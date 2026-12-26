package com.blcpgt.sdk.id.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("IdSdkProperties 配置屬性測試")
class IdSdkPropertiesTest {

    @Test
    @DisplayName("預設值與 Getter/Setter 覆蓋驗證")
    void shouldBindDefaultsAndOverrides() {
        IdSdkProperties properties = new IdSdkProperties();
        assertTrue(properties.getSnowflake().isAutoFingerprint());
        assertNull(properties.getSnowflake().getWorkerId());
        assertNull(properties.getSnowflake().getDatacenterId());
        assertTrue(properties.getSequence().isEnabled());
        assertEquals("DEFAULT", properties.getSequence().getDefaultTenantId());

        properties.getSnowflake().setWorkerId(2L);
        properties.getSnowflake().setDatacenterId(3L);
        properties.getSequence().setEnabled(false);
        properties.getSequence().setDefaultTenantId("TENANT_A");

        assertEquals(2L, properties.getSnowflake().getWorkerId());
        assertEquals(3L, properties.getSnowflake().getDatacenterId());
        assertFalse(properties.getSequence().isEnabled());
        assertEquals("TENANT_A", properties.getSequence().getDefaultTenantId());
    }
}
