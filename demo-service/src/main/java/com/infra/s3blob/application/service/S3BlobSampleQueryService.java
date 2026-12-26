package com.infra.s3blob.application.service;

import com.blcpgt.sdk.s3blob.application.exception.BlobNotFoundException;
import com.infra.s3blob.application.contract.BlobGottenResult;
import com.infra.s3blob.application.contract.BlobSearchedResult;
import com.infra.s3blob.application.contract.BlobStreamGottenResult;
import com.infra.s3blob.application.contract.DownloadBlobQuery;
import com.infra.s3blob.application.contract.GetBlobMetadataQuery;
import com.infra.s3blob.application.contract.ListBlobsQuery;
import com.infra.s3blob.application.contract.S3BlobSdkStatusGottenResult;
import com.infra.s3blob.application.port.in.DownloadBlobUseCase;
import com.infra.s3blob.application.port.in.GetBlobMetadataUseCase;
import com.infra.s3blob.application.port.in.GetS3BlobSdkStatusUseCase;
import com.infra.s3blob.application.port.in.ListBlobsUseCase;
import com.infra.s3blob.application.port.out.S3BlobSampleGatewayPort;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * S3Blob Sample 查詢應用服務 (CQRS Query Side — 遵循 AGENTS.md 3-9: {@code ...QueryService})
 * <p>
 * 實作全部唯讀查詢、下載與 SDK 狀態檢核用例，嚴格與命令側隔離。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Service
public class S3BlobSampleQueryService implements
        GetBlobMetadataUseCase,
        DownloadBlobUseCase,
        ListBlobsUseCase,
        GetS3BlobSdkStatusUseCase {

    private static final int DEFAULT_MAX_KEYS = 50;

    private final S3BlobSampleGatewayPort gatewayPort;

    /**
     * 建構 S3Blob 查詢應用服務
     *
     * @param gatewayPort 出站 S3Blob 閘道埠
     */
    public S3BlobSampleQueryService(S3BlobSampleGatewayPort gatewayPort) {
        this.gatewayPort = gatewayPort;
    }

    /**
     * 查詢物件中繼資料（若不存在則拋出 {@link BlobNotFoundException} 映射 HTTP 404）
     *
     * @param query 中繼查詢物件
     * @return 物件中繼結果
     */
    @Override
    public BlobGottenResult getMetadata(GetBlobMetadataQuery query) {
        return gatewayPort.stat(query.objectKey())
                .orElseThrow(() -> new BlobNotFoundException(
                        gatewayPort.getSdkStatus().defaultBucket(),
                        query.objectKey()));
    }

    /**
     * 串流下載指定物件
     *
     * @param query 下載查詢物件
     * @return 可自動關閉之串流下載結果
     */
    @Override
    public BlobStreamGottenResult download(DownloadBlobQuery query) {
        return gatewayPort.download(query.objectKey());
    }

    /**
     * 依前綴列舉物件摘要清單
     *
     * @param query 列舉查詢物件
     * @return 物件摘要清單
     */
    @Override
    public List<BlobSearchedResult> list(ListBlobsQuery query) {
        int effectiveMax = query.maxKeys() > 0 ? Math.min(query.maxKeys(), 1000) : DEFAULT_MAX_KEYS;
        return gatewayPort.list(query.prefix(), effectiveMax);
    }

    /**
     * 查詢當前 S3Blob SDK 裝配與配置狀態
     *
     * @return SDK 狀態 DTO
     */
    @Override
    public S3BlobSdkStatusGottenResult getStatus() {
        return gatewayPort.getSdkStatus();
    }
}
