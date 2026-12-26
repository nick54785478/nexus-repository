package com.infra.redis.infrastructure.persistence.ratelimit.entity;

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
 * Redis 限流測試紀錄 JPA 實體 (Table: {@code redis_rate_limit_record})
 * <p>
 * <b>【架構定位】</b><br>
 * 位於 {@code infrastructure/persistence/ratelimit/entity/}，繼承 {@link BaseEntity} 自動享有審計欄位。
 * 用於持久化每次透過 {@code /api/v1/redis-sample/rate-limit/check} 執行令牌桶限流測試之放行與攔截明細，
 * 便於透過查詢 API 或 H2 Console ({@code /h2-console}) 核對限流行為與全鏈路 {@code traceId}。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "redis_rate_limit_record")
public class RateLimitRecordJpaEntity extends BaseEntity {

    @Column(name = "resource_key", nullable = false, length = 128)
    private String resourceKey;

    @Column(name = "attempt_no", nullable = false)
    private Integer attemptNo;

    @Column(name = "max_permits", nullable = false)
    private Long maxPermits;

    @Column(name = "window_seconds", nullable = false)
    private Long windowSeconds;

    @Column(name = "allowed", nullable = false)
    private Boolean allowed;

    @Column(name = "status", nullable = false, length = 16)
    private String status;

    @Column(name = "trace_id", length = 64)
    private String traceId;

    @Column(name = "remark", length = 256)
    private String remark;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    /**
     * 建構限流測試紀錄實體
     *
     * @param id            雪花主鍵 ID
     * @param resourceKey   受保護資源鍵名
     * @param attemptNo     當次測試序號
     * @param maxPermits    視窗內最大允許次數
     * @param windowSeconds 時間視窗（秒）
     * @param allowed       是否獲准放行
     * @param traceId       全鏈路追蹤碼
     * @param remark        備註說明
     * @param recordedAt    紀錄時間
     */
    public RateLimitRecordJpaEntity(
            Long id,
            String resourceKey,
            Integer attemptNo,
            Long maxPermits,
            Long windowSeconds,
            Boolean allowed,
            String traceId,
            String remark,
            Instant recordedAt) {
        this.setId(id);
        this.setVersion(0);
        this.resourceKey = resourceKey;
        this.attemptNo = attemptNo;
        this.maxPermits = maxPermits;
        this.windowSeconds = windowSeconds;
        this.allowed = allowed;
        this.status = Boolean.TRUE.equals(allowed) ? "ALLOWED" : "REJECTED";
        this.traceId = traceId;
        this.remark = remark;
        this.recordedAt = recordedAt != null ? recordedAt : Instant.now();
    }

    /**
     * 新增前防禦性兜底版本號，確保不為 null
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
