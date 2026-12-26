package com.blcpgt.sdk.id.infra.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 取號表複合主鍵 (Sequence Composite Primary Key)
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Data
@Embeddable
@NoArgsConstructor
@AllArgsConstructor
public class SequencePrimaryKey implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 業務類型識別碼 (如 "ORDER", "INVOICE", "PAYMENT")
     */
    @Column(name = "biz_code", length = 64, nullable = false)
    private String bizCode;

    /**
     * 多租戶識別碼 (支援 SaaS 多租戶隔離，單租戶時填入 "DEFAULT")
     */
    @Column(name = "tenant_id", length = 64, nullable = false)
    private String tenantId;
}
