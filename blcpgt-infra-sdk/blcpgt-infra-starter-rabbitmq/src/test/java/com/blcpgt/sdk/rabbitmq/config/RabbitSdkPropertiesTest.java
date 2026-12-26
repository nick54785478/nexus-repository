package com.blcpgt.sdk.rabbitmq.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("RabbitSdkProperties 配置屬性測試")
class RabbitSdkPropertiesTest {

    @Test
    @DisplayName("預設值與 Getter/Setter 覆蓋驗證")
    void shouldBindDefaultsAndOverrides() {
        RabbitSdkProperties properties = new RabbitSdkProperties();
        assertTrue(properties.isEnabled());
        assertEquals(RabbitSdkProperties.Protocol.AMQP_0_9_1, properties.getProtocol());
        assertEquals("dlx.direct", properties.getDeadLetterExchange());
        assertEquals("dlx.queue", properties.getDeadLetterQueue());
        assertFalse(properties.isPluginMode());

        properties.setEnabled(false);
        properties.setProtocol(RabbitSdkProperties.Protocol.AMQP_1_0);
        properties.setDeadLetterExchange("custom.dlx");
        properties.setDeadLetterQueue("custom.dlq");
        properties.setPluginMode(true);

        assertFalse(properties.isEnabled());
        assertEquals(RabbitSdkProperties.Protocol.AMQP_1_0, properties.getProtocol());
        assertEquals("custom.dlx", properties.getDeadLetterExchange());
        assertEquals("custom.dlq", properties.getDeadLetterQueue());
        assertTrue(properties.isPluginMode());
    }
}
