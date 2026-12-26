package com.infra.s3blob.application.port.in;

import com.infra.s3blob.application.contract.BlobSearchedResult;
import com.infra.s3blob.application.contract.ListBlobsQuery;

import java.util.List;

/**
 * 列舉物件清單入站用例埠 (Inbound Port — 遵循 AGENTS.md 3-8: ...UseCase)
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public interface ListBlobsUseCase {

    /**
     * 依前綴列舉物件摘要清單
     *
     * @param query 列舉查詢物件
     * @return 物件摘要清單
     */
    List<BlobSearchedResult> list(ListBlobsQuery query);
}
