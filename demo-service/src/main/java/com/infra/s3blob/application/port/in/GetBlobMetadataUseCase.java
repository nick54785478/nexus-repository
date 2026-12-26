package com.infra.s3blob.application.port.in;

import com.infra.s3blob.application.contract.BlobGottenResult;
import com.infra.s3blob.application.contract.GetBlobMetadataQuery;

/**
 * 查詢物件中繼資料入站用例埠 (Inbound Port — 遵循 AGENTS.md 3-8: ...UseCase)
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public interface GetBlobMetadataUseCase {

    /**
     * 查詢目標物件中繼資料（不存在時拋出 {@code BlobNotFoundException} 映射 404）
     *
     * @param query 中繼資料查詢物件
     * @return 物件中繼結果
     */
    BlobGottenResult getMetadata(GetBlobMetadataQuery query);
}
