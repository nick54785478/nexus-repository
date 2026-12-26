package com.infra.redis.infrastructure.persistence.flashsale.repository;

import com.blcpgt.sdk.jpa.infra.persistence.repository.BaseRepository;
import com.infra.redis.infrastructure.persistence.flashsale.entity.FlashSaleRecordJpaEntity;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Redis 高併發秒殺壓測紀錄 Spring Data JPA 儲存庫
 * <p>
 * 繼承 {@link BaseRepository}，提供按時間倒序查詢最近壓測歷史之能力。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Repository
public interface FlashSaleRecordJpaRepository extends BaseRepository<FlashSaleRecordJpaEntity, Long> {

    /**
     * 查詢最新 20 筆高併發秒殺壓測紀錄（依記錄時間降序）
     *
     * @return 秒殺壓測紀錄清單
     */
    List<FlashSaleRecordJpaEntity> findTop20ByOrderByRecordedAtDesc();
}
