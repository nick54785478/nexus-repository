package com.blcpgt.sdk.id.infra.persistence.entity;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Sequence 實體與複合主鍵單元測試")
class SequenceEntityTest {

    @Test
    @DisplayName("SequencePrimaryKey 建構子與 Equals 測試")
    void testPrimaryKey() {
        SequencePrimaryKey pk1 = new SequencePrimaryKey("ORDER", "TENANT_1");
        SequencePrimaryKey pk2 = new SequencePrimaryKey("ORDER", "TENANT_1");

        assertEquals("ORDER", pk1.getBizCode());
        assertEquals("TENANT_1", pk1.getTenantId());
        assertEquals(pk1, pk2);
        assertEquals(pk1.hashCode(), pk2.hashCode());
        assertNotNull(pk1.toString());
    }

    @Test
    @DisplayName("Sequence 初始化與自增測試")
    void testSequenceAddOne() {
        SequencePrimaryKey pk = new SequencePrimaryKey("PAYMENT", "DEFAULT");
        Sequence sequence = new Sequence(pk);

        assertEquals(0L, sequence.getValue());
        assertNotNull(sequence.getResetDate());

        sequence.addOne();
        assertEquals(1L, sequence.getValue());

        sequence.addOne();
        assertEquals(2L, sequence.getValue());
    }

    @Test
    @DisplayName("Sequence 歸零重置測試")
    void testSequenceReset() {
        SequencePrimaryKey pk = new SequencePrimaryKey("INVOICE", "DEFAULT");
        Sequence sequence = new Sequence(pk);
        sequence.setValue(100L);

        // 模擬昨日
        LocalDate yesterday = LocalDate.now().minusDays(1);
        sequence.setResetDate(Date.from(yesterday.atStartOfDay().atZone(ZoneId.systemDefault()).toInstant()));

        assertEquals(100L, sequence.getValue());

        sequence.reset();

        assertEquals(0L, sequence.getValue());
        LocalDate resetDate = LocalDate.ofInstant(sequence.getResetDate().toInstant(), ZoneId.systemDefault());
        assertEquals(LocalDate.now(), resetDate);
    }
}
