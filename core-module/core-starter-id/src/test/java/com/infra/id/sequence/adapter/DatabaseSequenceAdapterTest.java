package com.infra.id.sequence.adapter;

import com.infra.id.config.InfraIdProperties;
import com.infra.id.sequence.entity.Sequence;
import com.infra.id.sequence.entity.SequencePrimaryKey;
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
import java.time.format.DateTimeFormatter;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("DatabaseSequenceAdapter 資料庫悲觀鎖取號測試")
class DatabaseSequenceAdapterTest {

    @Mock
    private EntityManager entityManager;

    private InfraIdProperties properties;
    private DatabaseSequenceAdapter adapter;

    @BeforeEach
    void setUp() {
        properties = new InfraIdProperties();
        adapter = new DatabaseSequenceAdapter(entityManager, properties);
    }

    @Test
    @DisplayName("當數據庫尚無記錄時自動初始化並產生流水號 1")
    void testNextSequenceInitial() {
        when(entityManager.find(eq(Sequence.class), any(SequencePrimaryKey.class), eq(LockModeType.PESSIMISTIC_WRITE)))
                .thenReturn(null);

        long seq = adapter.nextSequence("ORDER");

        assertEquals(1L, seq);
        verify(entityManager).persist(any(Sequence.class));
        verify(entityManager, times(2)).flush();
        verify(entityManager).refresh(any(Sequence.class), eq(LockModeType.PESSIMISTIC_WRITE));
    }

    @Test
    @DisplayName("同一天連續取號流水號連續累加")
    void testNextSequenceSameDayIncrement() {
        SequencePrimaryKey pk = new SequencePrimaryKey("ORDER", "DEFAULT");
        Sequence existing = new Sequence(pk);
        existing.setValue(10L); // 當前流水號為 10
        existing.setResetDate(new Date());

        when(entityManager.find(eq(Sequence.class), any(SequencePrimaryKey.class), eq(LockModeType.PESSIMISTIC_WRITE)))
                .thenReturn(existing);

        long seq = adapter.nextSequence("ORDER");

        assertEquals(11L, seq);
        assertEquals(11L, existing.getValue());
        verify(entityManager).flush();
    }

    @Test
    @DisplayName("跨日取號時自動歸零重置並產生流水號 1")
    void testNextSequenceCrossDayReset() {
        SequencePrimaryKey pk = new SequencePrimaryKey("ORDER", "DEFAULT");
        Sequence existing = new Sequence(pk);
        existing.setValue(999L);
        // 設定重置日為昨日
        LocalDate yesterday = LocalDate.now().minusDays(1);
        existing.setResetDate(Date.from(yesterday.atStartOfDay().atZone(ZoneId.systemDefault()).toInstant()));

        when(entityManager.find(eq(Sequence.class), any(SequencePrimaryKey.class), eq(LockModeType.PESSIMISTIC_WRITE)))
                .thenReturn(existing);

        long seq = adapter.nextSequence("ORDER");

        assertEquals(1L, seq); // 歸零後 +1 變成 1
        assertEquals(1L, existing.getValue());
        verify(entityManager).flush();
    }

    @Test
    @DisplayName("nextCode 產出標準格式化業務單號 (prefix-yyyyMMdd-seq)")
    void testNextCodeFormatting() {
        SequencePrimaryKey pk = new SequencePrimaryKey("ORD_PAY", "DEFAULT");
        Sequence existing = new Sequence(pk);
        existing.setValue(41L);
        existing.setResetDate(new Date());

        when(entityManager.find(eq(Sequence.class), any(SequencePrimaryKey.class), eq(LockModeType.PESSIMISTIC_WRITE)))
                .thenReturn(existing);

        String code = adapter.nextCode("ORD_PAY", "ORD", 6);

        String todayStr = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        assertEquals("ORD-" + todayStr + "-000042", code);
        verify(entityManager).flush();
    }
}
