package com.blcpgt.sdk.jpa.infra.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 統一通用 JPA 實體基礎抽象類 (BaseEntity)
 * <p>
 * <b>【架構定位與設計職責】</b><br>
 * 本抽象類位於 {@code blcpgt-infra-starter-jpa}，作為所有下游業務微服務 ORM 實體的基礎共用類別，
 * 內建統一的主鍵型別、Spring Data JPA 自動審計機制（建立者、更新者、建立時間、更新時間）以及可選之版本追蹤欄位。
 * </p>
 *
 * <p>
 * <b>【分散式雪花 ID 架構相容性】</b><br>
 * 本類別之 {@link #id} 欄位<b>嚴格禁止使用 {@code @GeneratedValue} 註解</b>。<br>
 * 在 DDD（領域驅動設計）與高併發分散式架構中，聚合根的主鍵 ID 統一由應用層透過分散式發號器
 * （如 {@code SequenceGeneratorPort} / Snowflake 雪花演算法）在實體建立前主動指派，而非依賴資料庫端自動遞增 (AUTO_INCREMENT / IDENTITY)。
 * </p>
 *
 * <p>
 * <b>【關於樂觀鎖 (Optimistic Locking) 與 @Version 的重要決策說明】</b><br>
 * <ul>
 *   <li><b>為什麼通用 BaseEntity 不加上 {@code @Version} 註解？</b><br>
 *       在 Hibernate 6/7 及 Spring Boot 3.x/4.x 中，實體狀態檢測（{@code AbstractEntityPersister.isTransient()}）機制十分嚴格：
 *       當實體被賦予手動指派的非 null 主鍵（雪花 ID），且同時宣告了 {@code @Version} 時，新建實體的版本初始為 {@code null}。
 *       Hibernate 會判定「既有 ID 卻無版本號」為狀態損壞的游離（Detached）實體，進而在持久化時拋出：
 *       {@code org.hibernate.PropertyValueException: Detached entity with generated id '...' has an uninitialized version value 'null'}。<br>
 *       為保證分散式雪花 ID 能無縫透過 {@code repository.save()} 進行持久化，通用基底類別不強制綁定 {@code @Version}。
 *   </li>
 *   <li><b>下游業務若需要樂觀鎖該如何處理？</b><br>
 *       若特定業務聚合（如庫存扣減、高頻並發狀態流轉等）需要樂觀鎖防護，可由該具體業務實體類別自行宣告：
 *       <pre>{@code
 *       @Version
 *       @Column(name = "version")
 *       private Integer version;
 *       }</pre>
 *       並確保在新建實體時與底層持久化生命週期協同，避免全域強加於無此需求的實體。
 *   </li>
 * </ul>
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Getter
@Setter
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class BaseEntity implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 實體唯一識別主鍵 (Primary Key)
     * <p>
     * 採用 64 位元長整數 (Long)，對齊分散式雪花算法 (Snowflake ID)。<br>
     * 不使用 {@code @GeneratedValue}，由業務應用層在儲存前主動賦值。
     * </p>
     */
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    /**
     * 資料記錄建立時間 (Created Timestamp)
     * <p>
     * 由 Spring Data JPA 的 {@link AuditingEntityListener} 在首次持久化時自動注入，
     * 資料寫入後不可更新 (updatable = false)。
     * </p>
     */
    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /**
     * 資料記錄最後更新時間 (Last Modified Timestamp)
     * <p>
     * 由 Spring Data JPA 的 {@link AuditingEntityListener} 在每次更新資料時自動維護。
     * </p>
     */
    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    /**
     * 資料記錄建立者帳號 / 操作人員識別 (Created By)
     * <p>
     * 由 {@link org.springframework.data.domain.AuditorAware} 結合使用者上下文協調自動填入，不可更新。
     * </p>
     */
    @CreatedBy
    @Column(name = "created_by", length = 64, updatable = false)
    private String createdBy;

    /**
     * 資料記錄最後修改者帳號 / 操作人員識別 (Last Modified By)
     * <p>
     * 由 {@link org.springframework.data.domain.AuditorAware} 結合使用者上下文協調在每次更新時自動更新。
     * </p>
     */
    @LastModifiedBy
    @Column(name = "updated_by", length = 64)
    private String updatedBy;

    /**
     * 業務版本號 / 樂觀鎖保留欄位 (Version)
     * <p>
     * 預設提供此通用資料庫欄位供業務追蹤或相容性使用。<br>
     * 本欄位未掛載 JPA {@code @Version}，以避免干擾分散式雪花 ID 的全新實體狀態判定。
     * </p>
     */
    @Column(name = "version")
    private Integer version;
}
