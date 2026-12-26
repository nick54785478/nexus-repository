package com.infra.s3blob.infrastructure.adapter;

import com.blcpgt.sdk.s3blob.application.contract.BlobObjectMetadata;
import com.blcpgt.sdk.s3blob.application.contract.BlobObjectStream;
import com.blcpgt.sdk.s3blob.application.contract.BlobObjectSummary;
import com.blcpgt.sdk.s3blob.application.contract.PresignedBlobUrl;
import com.blcpgt.sdk.s3blob.application.contract.UploadBlobCommand;
import com.blcpgt.sdk.s3blob.application.port.BlobKeyNamingStrategy;
import com.blcpgt.sdk.s3blob.application.port.BlobPresignOperator;
import com.blcpgt.sdk.s3blob.application.port.BlobStorageOperator;
import com.blcpgt.sdk.s3blob.config.S3BlobSdkProperties;
import com.blcpgt.sdk.s3blob.infra.support.BlobKeySanitizer;
import com.infra.s3blob.application.contract.BlobGottenResult;
import com.infra.s3blob.application.contract.BlobSearchedResult;
import com.infra.s3blob.application.contract.BlobStreamGottenResult;
import com.infra.s3blob.application.contract.PresignedUrlGottenResult;
import com.infra.s3blob.application.contract.S3BlobSdkStatusGottenResult;
import com.infra.s3blob.application.port.out.S3BlobSampleGatewayPort;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * S3Blob Sample 出站基礎設施適配器 (Outbound Adapter — 遵循 AGENTS.md 3-9: {@code ...Adapter})
 * <p>
 * 集中橋接 {@code blcpgt-infra-starter-s3blob} 導出之核心 Port，將 SDK 契約轉換為本服務應用層 DTO。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Component
public class S3BlobSampleGatewayAdapter implements S3BlobSampleGatewayPort {

    private final BlobStorageOperator blobStorageOperator;
    private final BlobPresignOperator blobPresignOperator;
    private final BlobKeyNamingStrategy blobKeyNamingStrategy;
    private final BlobKeySanitizer blobKeySanitizer;
    private final S3BlobSdkProperties properties;

    /**
     * 建構 S3Blob 基礎設施閘道適配器
     *
     * @param blobStorageOperator   SDK 核心儲存操作埠
     * @param blobPresignOperator   SDK 預簽名網址操作埠
     * @param blobKeyNamingStrategy SDK 命名策略 SPI
     * @param blobKeySanitizer      SDK 物件鍵淨化與前綴解析器
     * @param properties            SDK 外部化配置屬性
     */
    public S3BlobSampleGatewayAdapter(
            BlobStorageOperator blobStorageOperator,
            BlobPresignOperator blobPresignOperator,
            BlobKeyNamingStrategy blobKeyNamingStrategy,
            BlobKeySanitizer blobKeySanitizer,
            S3BlobSdkProperties properties) {
        this.blobStorageOperator = blobStorageOperator;
        this.blobPresignOperator = blobPresignOperator;
        this.blobKeyNamingStrategy = blobKeyNamingStrategy;
        this.blobKeySanitizer = blobKeySanitizer;
        this.properties = properties;
    }

    @Override
    public String generateSafeKey(String directory, String originalFilename) {
        return blobKeyNamingStrategy.generateKey(directory, originalFilename);
    }

    @Override
    public BlobGottenResult uploadBytes(
            String objectKey,
            byte[] content,
            String contentType,
            Map<String, String> userMetadata) {
        BlobObjectMetadata meta = blobStorageOperator.upload(
                UploadBlobCommand.ofBytes(null, objectKey, content, contentType, userMetadata));
        return toResult(meta);
    }

    @Override
    public BlobGottenResult uploadStream(
            String objectKey,
            InputStream inputStream,
            long contentLength,
            String contentType,
            Map<String, String> userMetadata) {
        BlobObjectMetadata meta = blobStorageOperator.upload(
                UploadBlobCommand.ofStream(null, objectKey, inputStream, contentLength, contentType, userMetadata));
        return toResult(meta);
    }

    @Override
    public BlobStreamGottenResult download(String objectKey) {
        BlobObjectStream stream = blobStorageOperator.download(objectKey);
        return new BlobStreamGottenResult(toResult(stream.getMetadata()), stream.getInputStream());
    }

    @Override
    public Optional<BlobGottenResult> stat(String objectKey) {
        return blobStorageOperator.stat(objectKey).map(this::toResult);
    }

    @Override
    public List<BlobSearchedResult> list(String prefix, int maxKeys) {
        return blobStorageOperator.listObjects(prefix, maxKeys).stream()
                .map(this::toSearchedResult)
                .toList();
    }

    @Override
    public BlobGottenResult copy(String sourceKey, String targetKey) {
        return toResult(blobStorageOperator.copy(null, sourceKey, null, targetKey));
    }

    @Override
    public void delete(String objectKey) {
        blobStorageOperator.delete(objectKey);
    }

    @Override
    public long deleteBatch(Collection<String> objectKeys) {
        return blobStorageOperator.deleteBatch(objectKeys);
    }

    @Override
    public PresignedUrlGottenResult presignDownload(String objectKey, Duration expiry, String downloadFilename) {
        PresignedBlobUrl presigned = blobPresignOperator.presignDownload(null, objectKey, expiry, downloadFilename);
        return toPresignedResult(presigned);
    }

    @Override
    public PresignedUrlGottenResult presignUpload(String objectKey, String contentType, Duration expiry) {
        PresignedBlobUrl presigned = blobPresignOperator.presignUpload(null, objectKey, contentType, expiry);
        return toPresignedResult(presigned);
    }

    @Override
    public S3BlobSdkStatusGottenResult getSdkStatus() {
        return new S3BlobSdkStatusGottenResult(
                properties.isEnabled(),
                properties.getDefaultBucket(),
                blobKeySanitizer.getNormalizedPrefix(),
                properties.getEndpoint(),
                properties.getPublicEndpoint(),
                properties.getRegion(),
                properties.isPathStyleAccess(),
                properties.isChecksumWhenRequired(),
                properties.isAutoCreateBucket(),
                String.valueOf(properties.getMultipartThreshold()),
                blobStorageOperator.getClass().getName(),
                blobPresignOperator.getClass().getName(),
                blobKeyNamingStrategy.getClass().getName()
        );
    }

    /**
     * 將 SDK {@link BlobObjectMetadata} 轉換為應用層 {@link BlobGottenResult}
     *
     * @param meta SDK 物件中繼資料
     * @return 應用層結果 DTO
     */
    private BlobGottenResult toResult(BlobObjectMetadata meta) {
        return new BlobGottenResult(
                meta.bucket(),
                meta.objectKey(),
                meta.size(),
                meta.contentType(),
                meta.eTag(),
                meta.lastModified(),
                meta.userMetadata()
        );
    }

    /**
     * 將 SDK {@link BlobObjectSummary} 轉換為應用層 {@link BlobSearchedResult}
     *
     * @param summary SDK 物件摘要
     * @return 應用層摘要 DTO
     */
    private BlobSearchedResult toSearchedResult(BlobObjectSummary summary) {
        return new BlobSearchedResult(
                summary.bucket(),
                summary.objectKey(),
                summary.size(),
                summary.eTag(),
                summary.lastModified()
        );
    }

    /**
     * 將 SDK {@link PresignedBlobUrl} 轉換為應用層 {@link PresignedUrlGottenResult}
     *
     * @param presigned SDK 預簽名契約
     * @return 應用層預簽名 DTO
     */
    private PresignedUrlGottenResult toPresignedResult(PresignedBlobUrl presigned) {
        return new PresignedUrlGottenResult(
                presigned.url(),
                presigned.httpMethod(),
                presigned.bucket(),
                presigned.objectKey(),
                presigned.expiresAt(),
                presigned.requiredHeaders()
        );
    }
}
