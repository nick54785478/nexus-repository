package com.infra.s3blob.application.port.in;

import com.infra.s3blob.application.contract.S3BlobSdkStatusGottenResult;

/**
 * 查詢 S3Blob SDK 裝配狀態入站用例埠 (Inbound Port — 遵循 AGENTS.md 3-8: ...UseCase)
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public interface GetS3BlobSdkStatusUseCase {

    /**
     * 查詢當前 S3Blob SDK 裝配與配置狀態
     *
     * @return SDK 狀態 DTO
     */
    S3BlobSdkStatusGottenResult getStatus();
}
