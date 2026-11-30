package com.infra.id.snowflake;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("SnowflakeIdGeneratorAdapter 雪花發號適配器測試")
class SnowflakeIdGeneratorAdapterTest {

    @Mock
    private SnowflakeIdGenerator snowflakeIdGenerator;

    @InjectMocks
    private SnowflakeIdGeneratorAdapter adapter;

    @Test
    @DisplayName("nextId 委託底層雪花演算法正確回傳 ID")
    void testNextId() {
        when(snowflakeIdGenerator.nextId()).thenReturn(123456789L);

        long id = adapter.nextId();
        assertEquals(123456789L, id);
        verify(snowflakeIdGenerator, times(1)).nextId();
    }

    @Test
    @DisplayName("nextCode 正確拼裝業務前綴與 ID")
    void testNextCodeWithPrefix() {
        when(snowflakeIdGenerator.nextId()).thenReturn(99887766L);

        String code = adapter.nextCode("ORD");
        assertEquals("ORD99887766", code);

        String blankPrefixCode = adapter.nextCode("  ");
        assertEquals("99887766", blankPrefixCode);
    }
}
