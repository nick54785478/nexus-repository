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
 * Redis 高併發秒殺壓測紀錄 JPA 實體 (Table: {@code redis_flash_sale_record})
 * <p>
 * <b>【架構定位】</b><br>
 * 位於 {@code infrastructure/persistence/flashsale/entity/}，繼承 {@link BaseEntity} 自動享有審計欄位。
 * 用於持久化每次高併發秒殺壓測結果（有鎖 vs 無鎖對比、成功數、剩餘庫存與是否超賣），
 * 方便於 API 或 H2 Console 進行歷史對照。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "redis_flash_sale_record")
public class FlashSaleRecordJpaEntity extends BaseEntity {

    @Column(name = "sku_id", nullable = false, length = 64)
    private String skuId;

    @Column(name = "initial_stock", nullable = false)
    private Integer initialStock;

    @Column(name = "concurrent_requests", nullable = false)
    private Integer concurrentRequests;

    @Column(name = "use_lock", nullable = false)
    private Boolean useLock;

    @Column(name = "lock_mode", nullable = false, length = 32)
    private String lockMode;

    @Column(name = "success_count", nullable = false)
    private Integer successCount;

    @Column(name = "out_of_stock_count", nullable = false)
    private Integer outOfStockCount;

    @Column(name = "lock_timeout_count", nullable = false)
    private Integer lockTimeoutCount;

    @Column(name = "final_stock", nullable = false)
    private Integer finalStock;

    @Column(name = "persisted_order_count", nullable = false)
    private Long persistedOrderCount;

    @Column(name = "oversold", nullable = false)
    private Boolean oversold;

    @Column(name = "elapsed_millis", nullable = false)
    private Long elapsedMillis;

    @Column(name = "trace_id", length = 64)
    private String traceId;

    @Column(name = "summary", length = 512)
    private String summary;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    /**
     * 建構高併發秒殺壓測紀錄實體
     *
     * @param id                 雪花主鍵 ID
     * @param skuId              商品編號
     * @param initialStock       初始庫存
     * @param concurrentRequests 併發請求數
     * @param useLock            是否啟用分散式鎖
     * @param lockMode           鎖模式
     * @param successCount       成功扣減筆數
     * @param outOfStockCount    庫存不足筆數
     * @param lockTimeoutCount   搶鎖逾時筆數
     * @param finalStock          壓測結束剩餘庫存
     * @param persistedOrderCount 資料庫實際寫入訂單筆數 ({@code redis_flash_sale_order})
     * @param oversold            是否超賣
     * @param elapsedMillis      總耗時（毫秒）
     * @param traceId            全鏈路追蹤碼
     * @param summary            結論摘要
     * @param recordedAt         紀錄時間
     */
    public FlashSaleRecordJpaEntity(
            Long id,
            String skuId,
            Integer initialStock,
            Integer concurrentRequests,
            Boolean useLock,
            String lockMode,
            Integer successCount,
            Integer outOfStockCount,
            Integer lockTimeoutCount,
            Integer finalStock,
            Long persistedOrderCount,
            Boolean oversold,
            Long elapsedMillis,
            String traceId,
            String summary,
            Instant recordedAt) {
        this.setId(id);
        this.setVersion(0);
        this.skuId = skuId;
        this.initialStock = initialStock;
        this.concurrentRequests = concurrentRequests;
        this.useLock = useLock;
        this.lockMode = lockMode;
        this.successCount = successCount;
        this.outOfStockCount = outOfStockCount;
        this.lockTimeoutCount = lockTimeoutCount;
        this.finalStock = finalStock;
        this.persistedOrderCount = persistedOrderCount != null ? persistedOrderCount : 0L;
        this.oversold = oversold;
        this.elapsedMillis = elapsedMillis;
        this.traceId = traceId;
        this.summary = summary;
        this.recordedAt = recordedAt != null ? recordedAt : Instant.now();
    }

    /**
     * 新增前防禦性兜底版本號與時間
     */
    @PrePersist
    public void prePersist() {
        if (this.getVersion() == null) {
            this.setVersion(0);
        }
        if (this.recordedAt == null) {
            this.recordedAt = Instant.now();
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
