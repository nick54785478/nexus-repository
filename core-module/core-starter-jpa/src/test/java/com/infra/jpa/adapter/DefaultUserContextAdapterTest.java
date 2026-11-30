package com.infra.jpa.adapter;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("DefaultUserContextAdapter 單元測試")
class DefaultUserContextAdapterTest {

    @Test
    @DisplayName("驗證預設系統用戶與租戶回傳值")
    void shouldReturnDefaultSystemContext() {
        DefaultUserContextAdapter adapter = new DefaultUserContextAdapter();

        assertEquals("SYSTEM", adapter.getCurrentUserId());
        assertEquals("SYSTEM", adapter.getCurrentUsername());
        assertEquals("DEFAULT", adapter.getCurrentTenantId());
    }
}
