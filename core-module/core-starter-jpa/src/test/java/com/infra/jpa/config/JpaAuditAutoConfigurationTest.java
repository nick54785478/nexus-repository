package com.infra.jpa.config;

import com.infra.common.port.audit.UserContextHolderPort;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.AuditorAware;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DisplayName("JpaAuditAutoConfiguration 自動裝配單元測試")
class JpaAuditAutoConfigurationTest {

    @Test
    @DisplayName("驗證 AuditorAware 正確讀取 UserContextHolderPort 中的使用者名稱")
    void shouldExtractAuditorFromUserContextPort() {
        JpaAuditAutoConfiguration configuration = new JpaAuditAutoConfiguration();

        UserContextHolderPort mockPort = mock(UserContextHolderPort.class);
        when(mockPort.getCurrentUsername()).thenReturn("custom-operator");

        AuditorAware<String> auditorAware = configuration.infraAuditorAware(mockPort);

        assertNotNull(auditorAware);
        Optional<String> currentAuditor = auditorAware.getCurrentAuditor();
        assertTrue(currentAuditor.isPresent());
        assertEquals("custom-operator", currentAuditor.get());
    }
}
