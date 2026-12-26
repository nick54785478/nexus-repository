package com.infra.redis.infrastructure.persistence.ratelimit.repository;

import com.blcpgt.sdk.jpa.infra.persistence.repository.BaseRepository;
import com.infra.redis.infrastructure.persistence.ratelimit.entity.RateLimitRecordJpaEntity;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Redis 限流測試紀錄 Spring Data JPA 儲存庫
 * <p>
 * 繼承 {@link BaseRepository}，提供按時間倒序查詢最近限流放行與攔截明細之能力。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Repository
public interface RateLimitRecordJpaRepository extends BaseRepository<RateLimitRecordJpaEntity, Long> {

    /**
     * 查詢最新 50 筆限流測試紀錄（依記錄時間降序）
     *
     * @return 限流測試紀錄清單
     */
    List<RateLimitRecordJpaEntity> findTop50ByOrderByRecordedAtDesc();

    /**
     * 依資源鍵查詢最新 50 筆限流測試紀錄（依記錄時間降序）
     *
     * @param resourceKey 限流資源鍵名
     * @return 限流測試紀錄清單
     */
    List<RateLimitRecordJpaEntity> findTop50ByResourceKeyOrderByRecordedAtDesc(String resourceKey);
}
