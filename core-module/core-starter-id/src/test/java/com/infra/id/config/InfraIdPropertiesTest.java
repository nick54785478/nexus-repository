package com.infra.id.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("InfraIdProperties 配置屬性測試")
class InfraIdPropertiesTest {

    @Test
    @DisplayName("預設值與 Getter/Setter 覆蓋")
    void testProperties() {
        InfraIdProperties properties = new InfraIdProperties();
        assertNotNull(properties.getSnowflake());
        assertNotNull(properties.getSequence());

        assertTrue(properties.getSnowflake().isAutoFingerprint());
        assertNull(properties.getSnowflake().getWorkerId());
        assertNull(properties.getSnowflake().getDatacenterId());

        assertTrue(properties.getSequence().isEnabled());
        assertEquals("DEFAULT", properties.getSequence().getDefaultTenantId());

        properties.getSnowflake().setAutoFingerprint(false);
        properties.getSnowflake().setWorkerId(3L);
        properties.getSnowflake().setDatacenterId(4L);

        properties.getSequence().setEnabled(false);
        properties.getSequence().setDefaultTenantId("TENANT_A");

        assertFalse(properties.getSnowflake().isAutoFingerprint());
        assertEquals(3L, properties.getSnowflake().getWorkerId());
        assertEquals(4L, properties.getSnowflake().getDatacenterId());

        assertFalse(properties.getSequence().isEnabled());
        assertEquals("TENANT_A", properties.getSequence().getDefaultTenantId());
    }
}
