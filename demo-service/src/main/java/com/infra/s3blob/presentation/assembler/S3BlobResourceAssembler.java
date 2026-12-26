package com.infra.s3blob.presentation.assembler;

import com.infra.s3blob.application.contract.BlobBatchDeletedResult;
import com.infra.s3blob.application.contract.BlobGottenResult;
import com.infra.s3blob.application.contract.BlobSearchedResult;
import com.infra.s3blob.application.contract.CopyBlobCommand;
import com.infra.s3blob.application.contract.DeleteBatchBlobsCommand;
import com.infra.s3blob.application.contract.DeleteBlobCommand;
import com.infra.s3blob.application.contract.DownloadBlobQuery;
import com.infra.s3blob.application.contract.GeneratePresignedDownloadCommand;
import com.infra.s3blob.application.contract.GeneratePresignedUploadCommand;
import com.infra.s3blob.application.contract.GetBlobMetadataQuery;
import com.infra.s3blob.application.contract.ListBlobsQuery;
import com.infra.s3blob.application.contract.PresignedUrlGottenResult;
import com.infra.s3blob.application.contract.S3BlobSdkStatusGottenResult;
import com.infra.s3blob.application.contract.UploadStreamBlobCommand;
import com.infra.s3blob.application.contract.UploadTextBlobCommand;
import com.infra.s3blob.presentation.resource.in.CopyBlobResource;
import com.infra.s3blob.presentation.resource.in.CreatePresignedDownloadResource;
import com.infra.s3blob.presentation.resource.in.CreatePresignedUploadResource;
import com.infra.s3blob.presentation.resource.in.DeleteBatchBlobsResource;
import com.infra.s3blob.presentation.resource.in.UploadTextBlobResource;
import com.infra.s3blob.presentation.resource.out.BlobBatchDeletedResource;
import com.infra.s3blob.presentation.resource.out.BlobListedResource;
import com.infra.s3blob.presentation.resource.out.BlobRetrievedResource;
import com.infra.s3blob.presentation.resource.out.BlobUploadedResource;
import com.infra.s3blob.presentation.resource.out.PresignedUrlCreatedResource;
import com.infra.s3blob.presentation.resource.out.S3BlobSdkStatusRetrievedResource;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.Collections;
import java.util.List;

/**
 * S3Blob 表現層防腐轉換器 (Presentation Assembler — 遵循 AGENTS.md ACL 規範)
 * <p>
 * 集中處理外部 HTTP Resource 載體與應用層 Command / Query / Result 之間的轉換，
 * 確保所有 Resource 維持嚴格純資料載體職責。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Component
public class S3BlobResourceAssembler {

    /**
     * 將純文字上傳請求載體轉為應用層命令
     *
     * @param resource 請求載體
     * @return {@link UploadTextBlobCommand}
     */
    public UploadTextBlobCommand toCommand(UploadTextBlobResource resource) {
        return new UploadTextBlobCommand(
                resource.directory(),
                resource.filename(),
                resource.content(),
                resource.contentType(),
                resource.userMetadata()
        );
    }

    /**
     * 將串流上傳參數轉為應用層命令
     *
     * @param directory        業務目錄
     * @param originalFilename 原始檔名
     * @param contentType      MIME 類型
     * @param contentLength    內容長度（未知時傳 {@code -1}）
     * @param inputStream      資料串流
     * @return {@link UploadStreamBlobCommand}
     */
    public UploadStreamBlobCommand toStreamCommand(
            String directory,
            String originalFilename,
            String contentType,
            long contentLength,
            InputStream inputStream) {
        return new UploadStreamBlobCommand(
                directory,
                originalFilename,
                contentType,
                contentLength,
                inputStream,
                Collections.emptyMap()
        );
    }

    /**
     * 將複製請求載體轉為應用層命令
     *
     * @param resource 請求載體
     * @return {@link CopyBlobCommand}
     */
    public CopyBlobCommand toCommand(CopyBlobResource resource) {
        return new CopyBlobCommand(resource.sourceKey(), resource.targetKey());
    }

    /**
     * 建立單筆刪除命令
     *
     * @param objectKey 物件鍵名
     * @return {@link DeleteBlobCommand}
     */
    public DeleteBlobCommand toDeleteCommand(String objectKey) {
        return new DeleteBlobCommand(objectKey);
    }

    /**
     * 將批次刪除請求載體轉為應用層命令
     *
     * @param resource 請求載體
     * @return {@link DeleteBatchBlobsCommand}
     */
    public DeleteBatchBlobsCommand toCommand(DeleteBatchBlobsResource resource) {
        return new DeleteBatchBlobsCommand(resource.objectKeys());
    }

    /**
     * 將預簽名下載請求載體轉為應用層命令
     *
     * @param resource 請求載體
     * @return {@link GeneratePresignedDownloadCommand}
     */
    public GeneratePresignedDownloadCommand toCommand(CreatePresignedDownloadResource resource) {
        return new GeneratePresignedDownloadCommand(
                resource.objectKey(),
                resource.expirySeconds(),
                resource.downloadFilename()
        );
    }

    /**
     * 將預簽名直傳請求載體轉為應用層命令
     *
     * @param resource 請求載體
     * @return {@link GeneratePresignedUploadCommand}
     */
    public GeneratePresignedUploadCommand toCommand(CreatePresignedUploadResource resource) {
        return new GeneratePresignedUploadCommand(
                resource.directory(),
                resource.originalFilename(),
                resource.contentType(),
                resource.expirySeconds()
        );
    }

    /**
     * 建立中繼資料查詢物件
     *
     * @param objectKey 物件鍵名
     * @return {@link GetBlobMetadataQuery}
     */
    public GetBlobMetadataQuery toMetadataQuery(String objectKey) {
        return new GetBlobMetadataQuery(objectKey);
    }

    /**
     * 建立串流下載查詢物件
     *
     * @param objectKey 物件鍵名
     * @return {@link DownloadBlobQuery}
     */
    public DownloadBlobQuery toDownloadQuery(String objectKey) {
        return new DownloadBlobQuery(objectKey);
    }

    /**
     * 建立列舉物件查詢物件
     *
     * @param prefix  前綴（可空）
     * @param maxKeys 最多筆數
     * @return {@link ListBlobsQuery}
     */
    public ListBlobsQuery toListQuery(String prefix, int maxKeys) {
        return new ListBlobsQuery(prefix, maxKeys);
    }

    /**
     * 將上傳／複製結果 DTO 轉為回應載體
     *
     * @param result 結果 DTO
     * @return {@link BlobUploadedResource}
     */
    public BlobUploadedResource toUploadedResource(BlobGottenResult result) {
        return new BlobUploadedResource(
                result.bucket(),
                result.objectKey(),
                result.size(),
                result.contentType(),
                result.eTag(),
                result.lastModified(),
                result.userMetadata()
        );
    }

    /**
     * 將中繼查詢結果 DTO 轉為回應載體
     *
     * @param result 結果 DTO
     * @return {@link BlobRetrievedResource}
     */
    public BlobRetrievedResource toRetrievedResource(BlobGottenResult result) {
        return new BlobRetrievedResource(
                result.bucket(),
                result.objectKey(),
                result.size(),
                result.contentType(),
                result.eTag(),
                result.lastModified(),
                result.userMetadata()
        );
    }

    /**
     * 將列舉摘要清單轉為回應載體清單
     *
     * @param results 摘要清單
     * @return {@link BlobListedResource} 清單
     */
    public List<BlobListedResource> toListedResources(List<BlobSearchedResult> results) {
        return results.stream()
                .map(r -> new BlobListedResource(r.bucket(), r.objectKey(), r.size(), r.eTag(), r.lastModified()))
                .toList();
    }

    /**
     * 將批次刪除結果 DTO 轉為回應載體
     *
     * @param result 結果 DTO
     * @return {@link BlobBatchDeletedResource}
     */
    public BlobBatchDeletedResource toBatchDeletedResource(BlobBatchDeletedResult result) {
        return new BlobBatchDeletedResource(result.requestedCount(), result.deletedCount());
    }

    /**
     * 將預簽名結果 DTO 轉為回應載體
     *
     * @param result 結果 DTO
     * @return {@link PresignedUrlCreatedResource}
     */
    public PresignedUrlCreatedResource toPresignedResource(PresignedUrlGottenResult result) {
        return new PresignedUrlCreatedResource(
                result.url(),
                result.httpMethod(),
                result.bucket(),
                result.objectKey(),
                result.expiresAt(),
                result.requiredHeaders()
        );
    }

    /**
     * 將 SDK 狀態 DTO 轉為回應載體
     *
     * @param result SDK 狀態 DTO
     * @return {@link S3BlobSdkStatusRetrievedResource}
     */
    public S3BlobSdkStatusRetrievedResource toStatusResource(S3BlobSdkStatusGottenResult result) {
        return new S3BlobSdkStatusRetrievedResource(
                result.enabled(),
                result.defaultBucket(),
                result.keyPrefix(),
                result.endpoint(),
                result.publicEndpoint(),
                result.region(),
                result.pathStyleAccess(),
                result.checksumWhenRequired(),
                result.autoCreateBucket(),
                result.multipartThreshold(),
                result.storageAdapter(),
                result.presignAdapter(),
                result.namingStrategy()
        );
    }
}
