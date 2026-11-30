package com.infra.rabbitmq.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("InfraRabbitProperties 配置屬性測試")
class InfraRabbitPropertiesTest {

    @Test
    @DisplayName("預設值與 Getter/Setter 覆蓋")
    void testProperties() {
        InfraRabbitProperties properties = new InfraRabbitProperties();
        assertTrue(properties.isEnabled());
        assertFalse(properties.isPluginMode());
        assertEquals("dlx.direct", properties.getDeadLetterExchange());
        assertEquals("dlx.queue", properties.getDeadLetterQueue());

        properties.setEnabled(false);
        properties.setPluginMode(true);
        properties.setDeadLetterExchange("custom.dlx");
        properties.setDeadLetterQueue("custom.dlq");

        assertFalse(properties.isEnabled());
        assertTrue(properties.isPluginMode());
        assertEquals("custom.dlx", properties.getDeadLetterExchange());
        assertEquals("custom.dlq", properties.getDeadLetterQueue());
    }
}
