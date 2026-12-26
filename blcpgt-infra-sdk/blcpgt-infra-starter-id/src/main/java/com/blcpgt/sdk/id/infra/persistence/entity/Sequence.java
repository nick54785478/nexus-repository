package com.blcpgt.sdk.id.infra.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.Objects;

/**
 * 業務取號列表實體，用於控制資料庫行級悲觀鎖取號不發生重複
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Entity
@ToString
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "infra_sequence")
public class Sequence {

    @Getter
    @EmbeddedId
    private SequencePrimaryKey pk;

    @Getter
    @Column(name = "seq_value", nullable = false)
    private Long value; // 流水號

    @Getter
    @Column(name = "reset_date", nullable = false)
    private Date resetDate; // 流水號歸零日

    public Sequence(SequencePrimaryKey pk) {
        this.pk = pk;
        this.reset();
    }

    /**
     * 取號 +1
     */
    public void addOne() {
        this.value = 1 + Objects.requireNonNullElse(this.value, 0L);
    }

    /**
     * 流水號歸零並同步更新重置日為今日
     */
    public void reset() {
        this.value = 0L;
        this.resetDate = Date.from(LocalDate.now().atStartOfDay().atZone(ZoneId.systemDefault()).toInstant());
    }

    public void setValue(Long value) {
        this.value = value;
    }

    public void setResetDate(Date resetDate) {
        this.resetDate = resetDate;
    }
}
