package com.blcpgt.sdk.s3blob.infra.adapter;

import com.blcpgt.sdk.s3blob.application.contract.BlobObjectMetadata;
import com.blcpgt.sdk.s3blob.application.contract.BlobObjectStream;
import com.blcpgt.sdk.s3blob.application.contract.BlobObjectSummary;
import com.blcpgt.sdk.s3blob.application.contract.UploadBlobCommand;
import com.blcpgt.sdk.s3blob.application.exception.BlobBucketNotFoundException;
import com.blcpgt.sdk.s3blob.application.exception.BlobNotFoundException;
import com.blcpgt.sdk.s3blob.application.exception.BlobStorageException;
import com.blcpgt.sdk.s3blob.application.exception.BlobValidationException;
import com.blcpgt.sdk.s3blob.application.port.BlobStorageOperator;
import com.blcpgt.sdk.s3blob.config.S3BlobSdkProperties;
import com.blcpgt.sdk.s3blob.infra.support.BlobKeySanitizer;
import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.AbortMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CompleteMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CompleteMultipartUploadResponse;
import software.amazon.awssdk.services.s3.model.CompletedMultipartUpload;
import software.amazon.awssdk.services.s3.model.CompletedPart;
import software.amazon.awssdk.services.s3.model.CopyObjectRequest;
import software.amazon.awssdk.services.s3.model.CopyObjectResponse;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.CreateMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CreateMultipartUploadResponse;
import software.amazon.awssdk.services.s3.model.Delete;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectsRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectsResponse;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.ObjectIdentifier;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.S3Object;
import software.amazon.awssdk.services.s3.model.UploadPartRequest;
import software.amazon.awssdk.services.s3.model.UploadPartResponse;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * {@link BlobStorageOperator} 之標準 S3 協議實作適配器 (SDK Outbound Adapter — AWS SDK v2 {@link S3Client})
 * <p>
 * <b>【核心能力與穩定性防護】</b>
 * <ul>
 *   <li><b>自動分片上傳</b>：當檔案大於 {@code multipart-threshold} 或串流長度未知 ({@code <= 0}) 時，
 *       自動切換 S3 Multipart Upload；若任一分片失敗立即執行 {@code abortMultipartUpload} 清理殘片。</li>
 *   <li><b>防 OOM 護欄</b>：{@link #downloadAsBytes} 同時校驗中繼資料大小與實際讀取串流總量，超限立即攔截。</li>
 *   <li><b>批次刪除切片</b>：自動依 S3 單次 1,000 筆上限分批執行 {@code DeleteObjects}。</li>
 *   <li><b>異常統一轉譯</b>：將所有 AWS SDK 例外轉譯為純 Java {@code core.BaseException} 子類，嚴禁廠商例外外洩。</li>
 * </ul>
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
@Slf4j
public class S3BlobStorageOperatorImpl implements BlobStorageOperator {

    /**
     * S3 DeleteObjects API 單次請求上限（協議規範 1,000 筆）
     */
    private static final int S3_MAX_BATCH_DELETE_SIZE = 1000;

    /**
     * 串流讀取暫存緩衝大小（8 KB）
     */
    private static final int STREAM_BUFFER_SIZE = 8192;

    private final S3Client s3Client;
    private final BlobKeySanitizer keySanitizer;
    private final S3BlobSdkProperties properties;

    /**
     * 已確認存在之 Bucket 名稱快取（避免開啟 {@code auto-create-bucket} 時每次上傳都重複呼叫 {@code headBucket}）
     */
    private final Set<String> verifiedBuckets = ConcurrentHashMap.newKeySet();

    /**
     * 建構 S3 物件儲存操作適配器
     *
     * @param s3Client     AWS SDK v2 同步 S3 用戶端
     * @param keySanitizer 物件鍵淨化與前綴解析器
     * @param properties   S3 Blob SDK 外部化配置屬性
     */
    public S3BlobStorageOperatorImpl(
            S3Client s3Client,
            BlobKeySanitizer keySanitizer,
            S3BlobSdkProperties properties) {
        this.s3Client = Objects.requireNonNull(s3Client, "s3Client 不得為 null");
        this.keySanitizer = Objects.requireNonNull(keySanitizer, "keySanitizer 不得為 null");
        this.properties = Objects.requireNonNull(properties, "properties 不得為 null");
    }

    /**
     * 上傳物件至 S3 相容儲存（自動依大小與長度決策走單次 PUT 或 Multipart Upload）
     *
     * @param command 上傳命令載體
     * @return 上傳完成後之物件中繼資料
     */
    @Override
    public BlobObjectMetadata upload(UploadBlobCommand command) {
        Objects.requireNonNull(command, "UploadBlobCommand 不得為 null");
        String bucket = resolveBucket(command.bucket());
        String fullKey = keySanitizer.resolveFullKey(command.objectKey());

        ensureBucketExistsIfConfigured(bucket);

        long threshold = resolveMultipartThreshold();
        long contentLength = command.contentLength();
        if (contentLength >= 0 && contentLength <= threshold) {
            return uploadSinglePut(bucket, fullKey, command);
        }
        return uploadMultipart(bucket, fullKey, command);
    }

    /**
     * 串流下載指定 S3 物件
     *
     * @param bucket    目標儲存桶名稱（可空）
     * @param objectKey 邏輯物件鍵名
     * @return 可自動關閉之物件串流包裝
     */
    @Override
    public BlobObjectStream download(String bucket, String objectKey) {
        String resolvedBucket = resolveBucket(bucket);
        String fullKey = keySanitizer.resolveFullKey(objectKey);
        try {
            ResponseInputStream<GetObjectResponse> stream = s3Client.getObject(
                    GetObjectRequest.builder()
                            .bucket(resolvedBucket)
                            .key(fullKey)
                            .build()
            );
            GetObjectResponse resp = stream.response();
            BlobObjectMetadata metadata = new BlobObjectMetadata(
                    resolvedBucket,
                    fullKey,
                    resp.contentLength() != null ? resp.contentLength() : -1L,
                    resp.contentType(),
                    stripQuotes(resp.eTag()),
                    resp.lastModified(),
                    resp.metadata()
            );
            return new BlobObjectStream(metadata, stream);
        } catch (NoSuchKeyException ex) {
            throw new BlobNotFoundException(resolvedBucket, fullKey, ex);
        } catch (NoSuchBucketException ex) {
            throw new BlobBucketNotFoundException(resolvedBucket, ex);
        } catch (S3Exception ex) {
            throw translateS3Exception("下載物件失敗", resolvedBucket, fullKey, ex);
        } catch (SdkException ex) {
            throw new BlobStorageException("下載物件連線異常: bucket=[" + resolvedBucket + "], key=[" + fullKey + "]", ex);
        }
    }

    /**
     * 下載小檔為位元組陣列（雙重校驗大小上限防 OOM）
     *
     * @param bucket    目標儲存桶名稱（可空）
     * @param objectKey 邏輯物件鍵名
     * @return 完整位元組陣列
     */
    @Override
    public byte[] downloadAsBytes(String bucket, String objectKey) {
        long maxBytes = resolveMaxInMemoryBytes();
        try (BlobObjectStream objectStream = download(bucket, objectKey)) {
            long declaredSize = objectStream.getMetadata().size();
            if (declaredSize > maxBytes) {
                throw new BlobValidationException(
                        "物件大小 (" + declaredSize + " bytes) 超過記憶體下載上限 (" + maxBytes
                                + " bytes)，請改用 download() 串流讀取");
            }
            return readStreamWithLimit(objectStream.getInputStream(), maxBytes);
        } catch (IOException ex) {
            throw new BlobStorageException("讀取下載物件串流失敗: key=[" + objectKey + "]", ex);
        }
    }

    /**
     * 查詢物件中繼資料（HEAD Object，不存在回傳 {@link Optional#empty()}）
     *
     * @param bucket    目標儲存桶名稱（可空）
     * @param objectKey 邏輯物件鍵名
     * @return 物件中繼資料
     */
    @Override
    public Optional<BlobObjectMetadata> stat(String bucket, String objectKey) {
        String resolvedBucket = resolveBucket(bucket);
        String fullKey = keySanitizer.resolveFullKey(objectKey);
        try {
            HeadObjectResponse resp = s3Client.headObject(
                    HeadObjectRequest.builder()
                            .bucket(resolvedBucket)
                            .key(fullKey)
                            .build()
            );
            return Optional.of(new BlobObjectMetadata(
                    resolvedBucket,
                    fullKey,
                    resp.contentLength() != null ? resp.contentLength() : -1L,
                    resp.contentType(),
                    stripQuotes(resp.eTag()),
                    resp.lastModified(),
                    resp.metadata()
            ));
        } catch (NoSuchKeyException ex) {
            return Optional.empty();
        } catch (NoSuchBucketException ex) {
            throw new BlobBucketNotFoundException(resolvedBucket, ex);
        } catch (S3Exception ex) {
            if (ex.statusCode() == 404) {
                return Optional.empty();
            }
            throw translateS3Exception("查詢物件中繼資料失敗", resolvedBucket, fullKey, ex);
        } catch (SdkException ex) {
            throw new BlobStorageException("查詢物件中繼資料連線異常: bucket=[" + resolvedBucket + "], key=[" + fullKey + "]", ex);
        }
    }

    /**
     * 判斷目標物件是否存在
     *
     * @param bucket    目標儲存桶名稱（可空）
     * @param objectKey 邏輯物件鍵名
     * @return 是否存在
     */
    @Override
    public boolean exists(String bucket, String objectKey) {
        return stat(bucket, objectKey).isPresent();
    }

    /**
     * 刪除單一物件（冪等操作）
     *
     * @param bucket    目標儲存桶名稱（可空）
     * @param objectKey 邏輯物件鍵名
     */
    @Override
    public void delete(String bucket, String objectKey) {
        String resolvedBucket = resolveBucket(bucket);
        String fullKey = keySanitizer.resolveFullKey(objectKey);
        try {
            s3Client.deleteObject(DeleteObjectRequest.builder()
                    .bucket(resolvedBucket)
                    .key(fullKey)
                    .build());
            log.debug("[S3Blob] 已刪除物件: Bucket=[{}], Key=[{}]", resolvedBucket, fullKey);
        } catch (NoSuchBucketException ex) {
            throw new BlobBucketNotFoundException(resolvedBucket, ex);
        } catch (S3Exception ex) {
            throw translateS3Exception("刪除物件失敗", resolvedBucket, fullKey, ex);
        } catch (SdkException ex) {
            throw new BlobStorageException("刪除物件連線異常: bucket=[" + resolvedBucket + "], key=[" + fullKey + "]", ex);
        }
    }

    /**
     * 批次刪除物件（自動依 S3 單次 1,000 筆上限切片）
     *
     * @param bucket     目標儲存桶名稱（可空）
     * @param objectKeys 欲刪除之邏輯物件鍵集合
     * @return 成功刪除總筆數
     */
    @Override
    public long deleteBatch(String bucket, Collection<String> objectKeys) {
        if (objectKeys == null || objectKeys.isEmpty()) {
            return 0L;
        }
        String resolvedBucket = resolveBucket(bucket);
        List<ObjectIdentifier> identifiers = objectKeys.stream()
                .filter(Objects::nonNull)
                .map(keySanitizer::resolveFullKey)
                .distinct()
                .map(key -> ObjectIdentifier.builder().key(key).build())
                .toList();
        if (identifiers.isEmpty()) {
            return 0L;
        }

        long totalDeleted = 0L;
        for (int start = 0; start < identifiers.size(); start += S3_MAX_BATCH_DELETE_SIZE) {
            int end = Math.min(start + S3_MAX_BATCH_DELETE_SIZE, identifiers.size());
            List<ObjectIdentifier> chunk = identifiers.subList(start, end);
            try {
                DeleteObjectsResponse resp = s3Client.deleteObjects(DeleteObjectsRequest.builder()
                        .bucket(resolvedBucket)
                        .delete(Delete.builder().objects(chunk).quiet(false).build())
                        .build());
                if (resp.hasErrors() && !resp.errors().isEmpty()) {
                    throw new BlobStorageException("批次刪除部分物件失敗: bucket=[" + resolvedBucket
                            + "], errorCount=" + resp.errors().size()
                            + ", firstError=" + resp.errors().get(0).message());
                }
                totalDeleted += resp.hasDeleted() ? resp.deleted().size() : chunk.size();
            } catch (NoSuchBucketException ex) {
                throw new BlobBucketNotFoundException(resolvedBucket, ex);
            } catch (S3Exception ex) {
                throw translateS3Exception("批次刪除物件失敗", resolvedBucket, "batch(" + chunk.size() + ")", ex);
            } catch (SdkException ex) {
                throw new BlobStorageException("批次刪除物件連線異常: bucket=[" + resolvedBucket + "]", ex);
            }
        }
        log.debug("[S3Blob] 批次刪除完成: Bucket=[{}], Requested=[{}], Deleted=[{}]",
                resolvedBucket, identifiers.size(), totalDeleted);
        return totalDeleted;
    }

    /**
     * 伺服器端物件複製（不經過應用程式記憶體）
     *
     * @param sourceBucket 來源儲存桶（可空）
     * @param sourceKey    來源邏輯物件鍵
     * @param targetBucket 目標儲存桶（可空）
     * @param targetKey    目標邏輯物件鍵
     * @return 複製後目標物件中繼資料
     */
    @Override
    public BlobObjectMetadata copy(String sourceBucket, String sourceKey, String targetBucket, String targetKey) {
        String srcBucket = resolveBucket(sourceBucket);
        String dstBucket = resolveBucket(targetBucket);
        String srcFullKey = keySanitizer.resolveFullKey(sourceKey);
        String dstFullKey = keySanitizer.resolveFullKey(targetKey);

        ensureBucketExistsIfConfigured(dstBucket);

        try {
            CopyObjectResponse resp = s3Client.copyObject(CopyObjectRequest.builder()
                    .sourceBucket(srcBucket)
                    .sourceKey(srcFullKey)
                    .destinationBucket(dstBucket)
                    .destinationKey(dstFullKey)
                    .build());
            String eTag = resp.copyObjectResult() != null ? stripQuotes(resp.copyObjectResult().eTag()) : null;
            Instant lastModified = resp.copyObjectResult() != null ? resp.copyObjectResult().lastModified() : Instant.now();
            log.debug("[S3Blob] 伺服器端複製完成: {}/{} -> {}/{}", srcBucket, srcFullKey, dstBucket, dstFullKey);
            return stat(dstBucket, dstFullKey)
                    .orElseGet(() -> new BlobObjectMetadata(
                            dstBucket, dstFullKey, -1L, UploadBlobCommand.DEFAULT_CONTENT_TYPE,
                            eTag, lastModified, Collections.emptyMap()));
        } catch (NoSuchKeyException ex) {
            throw new BlobNotFoundException(srcBucket, srcFullKey, ex);
        } catch (NoSuchBucketException ex) {
            throw new BlobBucketNotFoundException(srcBucket, ex);
        } catch (S3Exception ex) {
            throw translateS3Exception("複製物件失敗", dstBucket, dstFullKey, ex);
        } catch (SdkException ex) {
            throw new BlobStorageException("複製物件連線異常: " + srcBucket + "/" + srcFullKey, ex);
        }
    }

    /**
     * 依前綴列舉物件摘要（ListObjectsV2）
     *
     * @param bucket  儲存桶名稱（可空）
     * @param prefix  邏輯前綴（可空）
     * @param maxKeys 單次最多回傳筆數
     * @return 物件摘要清單
     */
    @Override
    public List<BlobObjectSummary> listObjects(String bucket, String prefix, int maxKeys) {
        if (maxKeys <= 0) {
            throw new BlobValidationException("列舉筆數上限 (maxKeys) 必須大於 0");
        }
        String resolvedBucket = resolveBucket(bucket);
        String fullPrefix = keySanitizer.resolveListPrefix(prefix);
        try {
            ListObjectsV2Request.Builder builder = ListObjectsV2Request.builder()
                    .bucket(resolvedBucket)
                    .maxKeys(maxKeys);
            if (!fullPrefix.isEmpty()) {
                builder.prefix(fullPrefix);
            }
            ListObjectsV2Response resp = s3Client.listObjectsV2(builder.build());
            if (!resp.hasContents()) {
                return Collections.emptyList();
            }
            return resp.contents().stream()
                    .map(obj -> toSummary(resolvedBucket, obj))
                    .toList();
        } catch (NoSuchBucketException ex) {
            throw new BlobBucketNotFoundException(resolvedBucket, ex);
        } catch (S3Exception ex) {
            throw translateS3Exception("列舉物件失敗", resolvedBucket, fullPrefix, ex);
        } catch (SdkException ex) {
            throw new BlobStorageException("列舉物件連線異常: bucket=[" + resolvedBucket + "]", ex);
        }
    }

    /**
     * 執行單次 PutObject 上傳（適用已知大小且不超過分片閾值之檔案）
     *
     * @param bucket  目標儲存桶
     * @param fullKey 完整物件鍵
     * @param command 上傳命令
     * @return 物件中繼資料
     */
    private BlobObjectMetadata uploadSinglePut(String bucket, String fullKey, UploadBlobCommand command) {
        try {
            PutObjectRequest.Builder reqBuilder = PutObjectRequest.builder()
                    .bucket(bucket)
                    .key(fullKey)
                    .contentType(command.contentType())
                    .contentLength(command.contentLength());
            if (!command.userMetadata().isEmpty()) {
                reqBuilder.metadata(command.userMetadata());
            }

            PutObjectResponse resp = s3Client.putObject(
                    reqBuilder.build(),
                    RequestBody.fromInputStream(command.inputStream(), command.contentLength())
            );
            log.debug("[S3Blob] 單次上傳完成: Bucket=[{}], Key=[{}], Size=[{}]", bucket, fullKey, command.contentLength());
            return new BlobObjectMetadata(
                    bucket,
                    fullKey,
                    command.contentLength(),
                    command.contentType(),
                    stripQuotes(resp.eTag()),
                    Instant.now(),
                    command.userMetadata()
            );
        } catch (NoSuchBucketException ex) {
            throw new BlobBucketNotFoundException(bucket, ex);
        } catch (S3Exception ex) {
            throw translateS3Exception("上傳物件失敗", bucket, fullKey, ex);
        } catch (SdkException ex) {
            throw new BlobStorageException("上傳物件連線異常: bucket=[" + bucket + "], key=[" + fullKey + "]", ex);
        }
    }

    /**
     * 執行 S3 Multipart Upload 分片上傳（適用大檔或未知長度串流；異常時自動 abort 清理殘片）
     *
     * @param bucket  目標儲存桶
     * @param fullKey 完整物件鍵
     * @param command 上傳命令
     * @return 合併後之物件中繼資料
     */
    private BlobObjectMetadata uploadMultipart(String bucket, String fullKey, UploadBlobCommand command) {
        int partSize = resolveMultipartPartSize();
        CreateMultipartUploadRequest.Builder initBuilder = CreateMultipartUploadRequest.builder()
                .bucket(bucket)
                .key(fullKey)
                .contentType(command.contentType());
        if (!command.userMetadata().isEmpty()) {
            initBuilder.metadata(command.userMetadata());
        }

        String uploadId = null;
        try {
            CreateMultipartUploadResponse initResp = s3Client.createMultipartUpload(initBuilder.build());
            uploadId = initResp.uploadId();

            List<CompletedPart> completedParts = new ArrayList<>();
            long totalBytes = 0L;
            int partNumber = 1;
            InputStream source = command.inputStream();

            while (true) {
                byte[] chunk = readExactChunk(source, partSize);
                if (chunk.length == 0) {
                    if (completedParts.isEmpty()) {
                        // 空串流亦須透過單次空上傳處理或上傳空分片，避免 CompleteMultipartUpload 空清單報錯
                        abortMultipartSilently(bucket, fullKey, uploadId);
                        return uploadSinglePut(bucket, fullKey,
                                UploadBlobCommand.ofBytes(bucket, fullKey, new byte[0],
                                        command.contentType(), command.userMetadata()));
                    }
                    break;
                }

                UploadPartResponse partResp = s3Client.uploadPart(
                        UploadPartRequest.builder()
                                .bucket(bucket)
                                .key(fullKey)
                                .uploadId(uploadId)
                                .partNumber(partNumber)
                                .contentLength((long) chunk.length)
                                .build(),
                        RequestBody.fromBytes(chunk)
                );
                completedParts.add(CompletedPart.builder()
                        .partNumber(partNumber)
                        .eTag(partResp.eTag())
                        .build());
                totalBytes += chunk.length;
                partNumber++;

                if (chunk.length < partSize) {
                    break;
                }
            }

            CompleteMultipartUploadResponse completeResp = s3Client.completeMultipartUpload(
                    CompleteMultipartUploadRequest.builder()
                            .bucket(bucket)
                            .key(fullKey)
                            .uploadId(uploadId)
                            .multipartUpload(CompletedMultipartUpload.builder().parts(completedParts).build())
                            .build()
            );
            log.info("[S3Blob] 分片上傳合併完成: Bucket=[{}], Key=[{}], Parts=[{}], TotalBytes=[{}]",
                    bucket, fullKey, completedParts.size(), totalBytes);
            return new BlobObjectMetadata(
                    bucket,
                    fullKey,
                    totalBytes,
                    command.contentType(),
                    stripQuotes(completeResp.eTag()),
                    Instant.now(),
                    command.userMetadata()
            );
        } catch (NoSuchBucketException ex) {
            abortMultipartSilently(bucket, fullKey, uploadId);
            throw new BlobBucketNotFoundException(bucket, ex);
        } catch (S3Exception ex) {
            abortMultipartSilently(bucket, fullKey, uploadId);
            throw translateS3Exception("分片上傳失敗", bucket, fullKey, ex);
        } catch (SdkException | IOException ex) {
            abortMultipartSilently(bucket, fullKey, uploadId);
            throw new BlobStorageException("分片上傳過程發生異常: bucket=[" + bucket + "], key=[" + fullKey + "]", ex);
        }
    }

    /**
     * 當分片上傳失敗時靜默中止並清理未合併碎片，避免殘留隱形儲存費用
     *
     * @param bucket   儲存桶名稱
     * @param fullKey  完整物件鍵
     * @param uploadId 分片上傳識別碼
     */
    private void abortMultipartSilently(String bucket, String fullKey, String uploadId) {
        if (uploadId == null || uploadId.isBlank()) {
            return;
        }
        try {
            s3Client.abortMultipartUpload(AbortMultipartUploadRequest.builder()
                    .bucket(bucket)
                    .key(fullKey)
                    .uploadId(uploadId)
                    .build());
            log.warn("[S3Blob] 已自動中止並清理失敗之分片上傳: Bucket=[{}], Key=[{}], UploadId=[{}]", bucket, fullKey, uploadId);
        } catch (RuntimeException abortEx) {
            log.error("[S3Blob] 中止分片上傳失敗（請檢查生命週期規則清理殘片）: Bucket=[{}], Key=[{}], UploadId=[{}], 原因: {}",
                    bucket, fullKey, uploadId, abortEx.getMessage(), abortEx);
        }
    }

    /**
     * 自輸入串流讀取最多 {@code maxChunkSize} 位元組（循環讀取直至填滿緩衝或抵達 EOF）
     *
     * @param source       輸入串流
     * @param maxChunkSize 單片目標大小
     * @return 實際讀取之位元組陣列（EOF 時回傳長度 0）
     * @throws IOException 讀取串流失敗時拋出
     */
    private byte[] readExactChunk(InputStream source, int maxChunkSize) throws IOException {
        byte[] buffer = new byte[maxChunkSize];
        int offset = 0;
        while (offset < maxChunkSize) {
            int read = source.read(buffer, offset, maxChunkSize - offset);
            if (read < 0) {
                break;
            }
            offset += read;
        }
        if (offset == maxChunkSize) {
            return buffer;
        }
        byte[] trimmed = new byte[offset];
        System.arraycopy(buffer, 0, trimmed, 0, offset);
        return trimmed;
    }

    /**
     * 在上限保護內將輸入串流完整讀取為位元組陣列，超過上限立即拋出 {@link BlobValidationException}
     *
     * @param inputStream 來源串流
     * @param maxBytes    允許讀取最大位元組數
     * @return 位元組陣列
     * @throws IOException 讀取串流失敗時拋出
     */
    private byte[] readStreamWithLimit(InputStream inputStream, long maxBytes) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[STREAM_BUFFER_SIZE];
        long total = 0L;
        int len;
        while ((len = inputStream.read(buf)) != -1) {
            total += len;
            if (total > maxBytes) {
                throw new BlobValidationException(
                        "物件實際讀取大小已超過記憶體下載上限 (" + maxBytes + " bytes)，請改用 download() 串流讀取");
            }
            out.write(buf, 0, len);
        }
        return out.toByteArray();
    }

    /**
     * 若啟用 {@code auto-create-bucket=true}，檢查並自動建立不存在之儲存桶（結果快取避免重複網路往返）
     *
     * @param bucket 目標儲存桶名稱
     */
    private void ensureBucketExistsIfConfigured(String bucket) {
        if (!properties.isAutoCreateBucket() || verifiedBuckets.contains(bucket)) {
            return;
        }
        try {
            s3Client.headBucket(HeadBucketRequest.builder().bucket(bucket).build());
            verifiedBuckets.add(bucket);
        } catch (S3Exception ex) {
            if (ex.statusCode() == 404) {
                log.info("[S3Blob] 偵測到儲存桶 [{}] 不存在且 auto-create-bucket=true，自動建立儲存桶", bucket);
                s3Client.createBucket(CreateBucketRequest.builder().bucket(bucket).build());
                verifiedBuckets.add(bucket);
                return;
            }
            throw translateS3Exception("檢查儲存桶狀態失敗", bucket, "", ex);
        }
    }

    /**
     * 解析有效儲存桶名稱（呼叫端未傳入時退回 {@code blcpgt.s3blob.default-bucket}）
     *
     * @param explicitBucket 呼叫端指定之 Bucket（可空）
     * @return 非空白之有效儲存桶名稱
     */
    private String resolveBucket(String explicitBucket) {
        String candidate = (explicitBucket != null && !explicitBucket.isBlank())
                ? explicitBucket.trim()
                : properties.getDefaultBucket();
        if (candidate == null || candidate.isBlank()) {
            throw new BlobValidationException("未指定儲存桶名稱 (bucket) 且未配置預設 blcpgt.s3blob.default-bucket");
        }
        return candidate;
    }

    /**
     * 解析自動分片上傳閾值位元組數
     *
     * @return 分片閾值（位元組）
     */
    private long resolveMultipartThreshold() {
        return properties.getMultipartThreshold() != null
                ? Math.max(properties.getMultipartThreshold().toBytes(), 1L)
                : 10L * 1024L * 1024L;
    }

    /**
     * 解析單片大小並強制不低於 S3 協議規範 5MB（上限避免整數溢位）
     *
     * @return 單片位元組大小
     */
    private int resolveMultipartPartSize() {
        long configured = properties.getMultipartPartSize() != null
                ? properties.getMultipartPartSize().toBytes()
                : S3BlobSdkProperties.MIN_MULTIPART_PART_BYTES;
        long clamped = Math.max(configured, S3BlobSdkProperties.MIN_MULTIPART_PART_BYTES);
        return (int) Math.min(clamped, 256L * 1024L * 1024L);
    }

    /**
     * 解析 {@link #downloadAsBytes} 記憶體防 OOM 上限
     *
     * @return 最大位元組數
     */
    private long resolveMaxInMemoryBytes() {
        return properties.getMaxInMemoryBytes() != null && properties.getMaxInMemoryBytes().toBytes() > 0
                ? properties.getMaxInMemoryBytes().toBytes()
                : 10L * 1024L * 1024L;
    }

    /**
     * 將 AWS SDK {@link S3Exception} 轉譯為純 Java 核心業務異常
     *
     * @param action 操作說明
     * @param bucket 儲存桶名稱
     * @param key    物件鍵名
     * @param ex     原始 S3 例外
     * @return 轉譯後之非受檢例外
     */
    private RuntimeException translateS3Exception(String action, String bucket, String key, S3Exception ex) {
        String errorCode = ex.awsErrorDetails() != null ? ex.awsErrorDetails().errorCode() : "";
        if ("NoSuchKey".equals(errorCode) || ex.statusCode() == 404) {
            return new BlobNotFoundException(bucket, key, ex);
        }
        if ("NoSuchBucket".equals(errorCode)) {
            return new BlobBucketNotFoundException(bucket, ex);
        }
        return new BlobStorageException(
                action + " (status=" + ex.statusCode() + ", code=" + errorCode
                        + ", bucket=" + bucket + ", key=" + key + "): " + ex.getMessage(),
                ex
        );
    }

    /**
     * 將 AWS {@link S3Object} 映射為純 Java {@link BlobObjectSummary}
     *
     * @param bucket 儲存桶名稱
     * @param obj    S3 物件摘要
     * @return {@link BlobObjectSummary}
     */
    private BlobObjectSummary toSummary(String bucket, S3Object obj) {
        return new BlobObjectSummary(
                bucket,
                obj.key(),
                obj.size() != null ? obj.size() : 0L,
                stripQuotes(obj.eTag()),
                obj.lastModified()
        );
    }

    /**
     * 去除 S3 ETag 外層雙引號（例如 {@code "\"abc123\""} -> {@code "abc123"}）
     *
     * @param rawETag 原始 ETag
     * @return 清理後之 ETag
     */
    private String stripQuotes(String rawETag) {
        if (rawETag == null) {
            return null;
        }
        String trimmed = rawETag.trim();
        if (trimmed.length() >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
            return trimmed.substring(1, trimmed.length() - 1);
        }
        return trimmed;
    }
}
