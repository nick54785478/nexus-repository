package com.infra.redis.infrastructure.persistence.flashsale.entity;

import com.blcpgt.sdk.jpa.infra.persistence.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Redis 高併發搶購成功訂單明細 JPA 實體 (Table: {@code redis_flash_sale_order})
 * <p>
 * <b>【架構定位】</b><br>
 * 位於 {@code infrastructure/persistence/flashsale/entity/}，繼承 {@link BaseEntity} 自動享有審計欄位。
 * 用於在 10,000 搶 10 等高併發秒殺壓測中，將每一筆搶購成功之訂單真實寫入資料庫，
 * 讓開發者可直接透過查詢 API 或 H2 Console ({@code SELECT COUNT(*) FROM redis_flash_sale_order})
 * 驗證「有鎖嚴格寫入 10 筆零超賣」與「無鎖寫入大量超賣髒單」之實測對比。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "redis_flash_sale_order")
public class FlashSaleOrderJpaEntity extends BaseEntity {

    @Column(name = "sku_id", nullable = false, length = 64)
    private String skuId;

    @Column(name = "buyer_id", nullable = false, length = 64)
    private String buyerId;

    @Column(name = "lock_mode", nullable = false, length = 32)
    private String lockMode;

    @Column(name = "stock_after_deduct", nullable = false)
    private Integer stockAfterDeduct;

    @Column(name = "trace_id", length = 64)
    private String traceId;

    @Column(name = "created_order_at", nullable = false)
    private Instant createdOrderAt;

    /**
     * 建構搶購成功訂單明細實體
     *
     * @param id               雪花主鍵訂單號
     * @param skuId            商品編號
     * @param buyerId          搶購買家識別碼
     * @param lockMode         扣減當下使用之鎖模式（WATCHDOG / FAIR_WATCHDOG / NONE）
     * @param stockAfterDeduct 扣減後剩餘庫存
     * @param traceId          全鏈路追蹤碼
     * @param createdOrderAt   成單時間
     */
    public FlashSaleOrderJpaEntity(
            Long id,
            String skuId,
            String buyerId,
            String lockMode,
            Integer stockAfterDeduct,
            String traceId,
            Instant createdOrderAt) {
        this.setId(id);
        this.setVersion(0);
        this.skuId = skuId;
        this.buyerId = buyerId;
        this.lockMode = lockMode;
        this.stockAfterDeduct = stockAfterDeduct;
        this.traceId = traceId;
        this.createdOrderAt = createdOrderAt != null ? createdOrderAt : Instant.now();
    }

    /**
     * 新增前防禦性兜底版本號與成單時間
     */
    @PrePersist
    public void prePersist() {
        if (this.getVersion() == null) {
            this.setVersion(0);
        }
        if (this.createdOrderAt == null) {
            this.createdOrderAt = Instant.now();
        }
    }

    /**
     * 更新前防禦性兜底版本號
     */
    @PreUpdate
    public void preUpdate() {
        if (this.getVersion() == null) {
            this.setVersion(1);
        }
    }
}
