package com.blcpgt.sdk.id.infra.adapter;

import com.blcpgt.sdk.id.application.port.SequenceGenerator;
import com.blcpgt.sdk.id.config.IdSdkProperties;
import com.blcpgt.sdk.id.infra.persistence.entity.Sequence;
import com.blcpgt.sdk.id.infra.persistence.entity.SequencePrimaryKey;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * 基於資料庫行級悲觀鎖的 {@link SequenceGenerator} 實作類別 (SDK Implementation)
 * <p>
 * 直接透過標準 JPA {@link EntityManager} 執行 {@link LockModeType#PESSIMISTIC_WRITE} 排他鎖查詢，
 * 搭配 {@link Propagation#REQUIRES_NEW} 獨立短事務立即提交釋放行鎖，並支援跨日自動歸零。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
@Slf4j
@RequiredArgsConstructor
public class DatabaseSequenceGenerator implements SequenceGenerator {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final EntityManager entityManager;
    private final IdSdkProperties properties;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public long nextSequence(String sequenceKey) {
        String safeKey = (sequenceKey != null && !sequenceKey.isBlank()) ? sequenceKey.trim() : "GENERAL";
        String tenantId = properties.getSequence().getDefaultTenantId();
        SequencePrimaryKey pk = new SequencePrimaryKey(safeKey, tenantId);

        Sequence sequence = entityManager.find(Sequence.class, pk, LockModeType.PESSIMISTIC_WRITE);

        if (sequence == null) {
            log.info("[ID-SDK] 初始化全新業務取號記錄: bizCode=[{}], tenantId=[{}]", safeKey, tenantId);
            sequence = new Sequence(pk);
            entityManager.persist(sequence);
            entityManager.flush();
            entityManager.refresh(sequence, LockModeType.PESSIMISTIC_WRITE);
        }

        LocalDate today = LocalDate.now();
        LocalDate lastResetDate = LocalDate.ofInstant(sequence.getResetDate().toInstant(), ZoneId.systemDefault());
        if (lastResetDate.isBefore(today)) {
            log.debug("[ID-SDK] 跨日觸發序號歸零: bizCode=[{}], 前次歸零日=[{}], 今日=[{}]", safeKey, lastResetDate, today);
            sequence.reset();
        }

        sequence.addOne();
        entityManager.flush();

        log.debug("[ID-SDK] 成功獲取連續流水號: bizCode=[{}], value=[{}]", safeKey, sequence.getValue());
        return sequence.getValue();
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public String nextCode(String sequenceKey, String prefix, int length) {
        long seq = nextSequence(sequenceKey);
        String dateStr = LocalDate.now().format(DATE_FORMATTER);
        int safeLength = Math.max(length, 1);
        String formattedSeq = String.format("%0" + safeLength + "d", seq);

        String safePrefix = (prefix != null && !prefix.isBlank()) ? prefix.trim() + "-" : "";
        return safePrefix + dateStr + "-" + formattedSeq;
    }
}
