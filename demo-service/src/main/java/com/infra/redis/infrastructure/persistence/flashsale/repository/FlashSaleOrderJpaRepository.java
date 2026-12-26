package com.infra.redis.infrastructure.persistence.flashsale.repository;

import com.blcpgt.sdk.jpa.infra.persistence.repository.BaseRepository;
import com.infra.redis.infrastructure.persistence.flashsale.entity.FlashSaleOrderJpaEntity;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Redis 高併發搶購成功訂單明細 Spring Data JPA 儲存庫
 * <p>
 * 繼承 {@link BaseRepository}，提供依商品編號統計實際落庫訂單筆數、查詢訂單明細與重置指定商品測試訂單之能力。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Repository
public interface FlashSaleOrderJpaRepository extends BaseRepository<FlashSaleOrderJpaEntity, Long> {

    /**
     * 統計指定商品於資料庫實際寫入之訂單總筆數
     *
     * @param skuId 商品編號
     * @return 資料庫實際訂單筆數
     */
    long countBySkuId(String skuId);

    /**
     * 依商品編號查詢最新 100 筆成功訂單（依成單時間升序）
     *
     * @param skuId 商品編號
     * @return 搶購訂單清單
     */
    List<FlashSaleOrderJpaEntity> findTop100BySkuIdOrderByCreatedOrderAtAsc(String skuId);

    /**
     * 查詢全表最新 100 筆成功訂單（依成單時間降序）
     *
     * @return 搶購訂單清單
     */
    List<FlashSaleOrderJpaEntity> findTop100ByOrderByCreatedOrderAtDesc();

    /**
     * 清除指定商品既有測試訂單（供同商品編號重新執行壓測前使用）
     *
     * @param skuId 商品編號
     */
    void deleteBySkuId(String skuId);
}
