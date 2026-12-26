package com.infra.s3blob.application.port.in;

import com.infra.s3blob.application.contract.BlobStreamGottenResult;
import com.infra.s3blob.application.contract.DownloadBlobQuery;

/**
 * 串流下載物件入站用例埠 (Inbound Port — 遵循 AGENTS.md 3-8: ...UseCase)
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public interface DownloadBlobUseCase {

    /**
     * 串流下載目標物件
     *
     * @param query 下載查詢物件
     * @return 可自動關閉之串流結果
     */
    BlobStreamGottenResult download(DownloadBlobQuery query);
}
