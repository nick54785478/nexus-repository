package com.infra.kafka.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("InfraKafkaProperties 配置屬性測試")
class InfraKafkaPropertiesTest {

    @Test
    @DisplayName("預設值與 Getter/Setter 覆蓋")
    void testProperties() {
        InfraKafkaProperties properties = new InfraKafkaProperties();
        assertTrue(properties.isEnabled());
        assertTrue(properties.isTraceEnabled());
        assertEquals(3, properties.getMaxRetries());

        properties.setEnabled(false);
        properties.setTraceEnabled(false);
        properties.setMaxRetries(5);

        assertFalse(properties.isEnabled());
        assertFalse(properties.isTraceEnabled());
        assertEquals(5, properties.getMaxRetries());
    }
}
