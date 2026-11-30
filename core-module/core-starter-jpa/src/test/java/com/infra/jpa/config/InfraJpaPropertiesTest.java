package com.infra.jpa.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("InfraJpaProperties 配置屬性測試")
class InfraJpaPropertiesTest {

    @Test
    @DisplayName("預設值與 Getter/Setter 覆蓋")
    void testProperties() {
        InfraJpaProperties properties = new InfraJpaProperties();
        assertTrue(properties.isEnabled());
        assertNotNull(properties.getAudit());
        assertTrue(properties.getAudit().isEnabled());

        properties.setEnabled(false);
        properties.getAudit().setEnabled(false);

        assertFalse(properties.isEnabled());
        assertFalse(properties.getAudit().isEnabled());

        InfraJpaProperties.Audit newAudit = new InfraJpaProperties.Audit();
        newAudit.setEnabled(true);
        properties.setAudit(newAudit);
        assertTrue(properties.getAudit().isEnabled());
    }
}
