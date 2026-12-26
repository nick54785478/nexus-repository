package com.blcpgt.sdk.id.infra.adapter;

import com.blcpgt.sdk.id.config.IdSdkProperties;
import com.blcpgt.sdk.id.infra.persistence.entity.Sequence;
import com.blcpgt.sdk.id.infra.persistence.entity.SequencePrimaryKey;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("DatabaseSequenceGenerator 連續流水號單元測試")
class DatabaseSequenceGeneratorTest {

    @Mock
    private EntityManager entityManager;

    private IdSdkProperties properties;
    private DatabaseSequenceGenerator generator;

    @BeforeEach
    void setUp() {
        properties = new IdSdkProperties();
        generator = new DatabaseSequenceGenerator(entityManager, properties);
    }

    @Test
    @DisplayName("首次取號不存在時自動初始化 Sequence 實體並遞增為 1")
    void shouldInitializeAndIncrementWhenSequenceNotFound() {
        SequencePrimaryKey pk = new SequencePrimaryKey("ORDER", "DEFAULT");
        when(entityManager.find(Sequence.class, pk, LockModeType.PESSIMISTIC_WRITE)).thenReturn(null);

        long seq = generator.nextSequence("ORDER");

        assertEquals(1L, seq);
        verify(entityManager).persist(any(Sequence.class));
        verify(entityManager).refresh(any(Sequence.class), eq(LockModeType.PESSIMISTIC_WRITE));
        verify(entityManager, times(2)).flush();
    }

    @Test
    @DisplayName("當日已有紀錄時直接累加並產生格式化業務單號")
    void shouldIncrementAndFormatCode() {
        SequencePrimaryKey pk = new SequencePrimaryKey("TASK", "DEFAULT");
        Sequence existing = new Sequence(pk);
        existing.addOne(); // value = 1
        when(entityManager.find(Sequence.class, pk, LockModeType.PESSIMISTIC_WRITE)).thenReturn(existing);

        String code = generator.nextCode("TASK", "TSK", 6);

        assertTrue(code.startsWith("TSK-"));
        assertTrue(code.endsWith("-000002"));
        assertEquals(2L, existing.getValue());
    }

    @Test
    @DisplayName("跨日時應自動歸零後遞增為 1")
    void shouldResetSequenceOnNewDay() {
        SequencePrimaryKey pk = new SequencePrimaryKey("INV", "DEFAULT");
        Sequence existing = new Sequence(pk);
        existing.setValue(99L);
        Date yesterday = Date.from(LocalDate.now().minusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant());
        existing.setResetDate(yesterday);
        when(entityManager.find(Sequence.class, pk, LockModeType.PESSIMISTIC_WRITE)).thenReturn(existing);

        long seq = generator.nextSequence("INV");

        assertEquals(1L, seq);
    }
}
