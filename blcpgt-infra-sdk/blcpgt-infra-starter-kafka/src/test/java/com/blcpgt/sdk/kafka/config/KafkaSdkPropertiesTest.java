package com.blcpgt.sdk.kafka.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("KafkaSdkProperties 配置屬性測試")
class KafkaSdkPropertiesTest {

    /**
     * Feature: KafkaSdkProperties 配置屬性
     * Scenario: 驗證預設屬性值與 Setter/Getter 異動
     * Given 建立預設 KafkaSdkProperties 實例
     * When 讀取預設值並透過 Setter 修改屬性
     * Then 應正確回傳預設值與更新後數值
     */
    @Test
    @DisplayName("預設值與 Getter/Setter 覆蓋驗證")
    void shouldBindDefaultsAndOverrides() {
        KafkaSdkProperties properties = new KafkaSdkProperties();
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
