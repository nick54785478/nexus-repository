package com.infra.id.sequence.adapter;

import com.infra.common.port.id.SequenceGeneratorPort;
import com.infra.id.config.InfraIdProperties;
import com.infra.id.sequence.entity.Sequence;
import com.infra.id.sequence.entity.SequencePrimaryKey;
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
 * 基於資料庫悲觀鎖的連續流水號生成器適配器 (Database Sequence Adapter)
 * <p>
 * <b>【架構定位】</b><br>
 * 本類別為 Secondary Adapter，實作 {@code core-common} 之 {@link SequenceGeneratorPort}。
 * 專為解決「發票號、訂單號、審批單號」等需要嚴格單調連續不跳號、支援每日自動重置歸零的強業務標識需求。
 * </p>
 * <p>
 * <b>【零侵入與無縫跨資料庫設計】</b><br>
 * 本適配器直接透過 JPA 規範標準之 {@link EntityManager} 進行悲觀排他鎖查找 (PESSIMISTIC_WRITE)，<br>
 * 徹底告別對 Spring Data JPA Repository 掃描的依賴，下游微服務引入本 Starter 後無需配置任何 {@code @EnableJpaRepositories}，<br>
 * 並且由 Hibernate 方言層（Dialect）自動抹平 MySQL、PostgreSQL、Oracle、SQL Server、H2 等所有 RDBMS 的行鎖與 DDL 語法差異。
 * </p>
 * <p>
 * <b>【關鍵事務策略】</b><br>
 * 核心取號方法標註 {@link Propagation#REQUIRES_NEW}。
 * 取號後立即提交獨立事務釋放行級排他鎖，防止外部長事務佔用行鎖導致高並發下的鎖等待逾時。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Slf4j
@RequiredArgsConstructor
public class DatabaseSequenceAdapter implements SequenceGeneratorPort {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final EntityManager entityManager;
    private final InfraIdProperties properties;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public long nextSequence(String sequenceKey) {
        String safeKey = (sequenceKey != null && !sequenceKey.isBlank()) ? sequenceKey.trim() : "GENERAL";
        String tenantId = properties.getSequence().getDefaultTenantId();
        SequencePrimaryKey pk = new SequencePrimaryKey(safeKey, tenantId);

        // 1. 標準 JPA 行級悲觀排他鎖查詢 (由 Hibernate 方言自動翻譯為目標 RDBMS 的 FOR UPDATE)
        Sequence sequence = entityManager.find(Sequence.class, pk, LockModeType.PESSIMISTIC_WRITE);

        if (sequence == null) {
            log.info("[Sequence] 初始化全新業務取號記錄: bizCode=[{}], tenantId=[{}]", safeKey, tenantId);
            sequence = new Sequence(pk);
            entityManager.persist(sequence);
            entityManager.flush();
            // 對全新插入的實體鎖定
            entityManager.refresh(sequence, LockModeType.PESSIMISTIC_WRITE);
        }

        // 2. 跨日原子判斷：若上次重置日早於今日，立即歸零
        LocalDate today = LocalDate.now();
        LocalDate lastResetDate = LocalDate.ofInstant(sequence.getResetDate().toInstant(), ZoneId.systemDefault());
        if (lastResetDate.isBefore(today)) {
            log.debug("[Sequence] 跨日觸發序號歸零: bizCode=[{}], 前次歸零日=[{}], 今日=[{}]", safeKey, lastResetDate, today);
            sequence.reset();
        }

        // 3. 流水號自增
        sequence.addOne();

        // 4. 強制寫入並刷新
        entityManager.flush();

        log.debug("[Sequence] 成功獲取連續流水號: bizCode=[{}], value=[{}]", safeKey, sequence.getValue());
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
