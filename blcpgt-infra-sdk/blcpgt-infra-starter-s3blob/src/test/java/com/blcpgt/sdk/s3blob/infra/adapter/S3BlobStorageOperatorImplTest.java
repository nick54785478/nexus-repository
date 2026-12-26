package com.blcpgt.sdk.s3blob.infra.adapter;

import com.blcpgt.sdk.s3blob.application.contract.BlobObjectMetadata;
import com.blcpgt.sdk.s3blob.application.contract.BlobObjectStream;
import com.blcpgt.sdk.s3blob.application.contract.BlobObjectSummary;
import com.blcpgt.sdk.s3blob.application.contract.UploadBlobCommand;
import com.blcpgt.sdk.s3blob.application.exception.BlobBucketNotFoundException;
import com.blcpgt.sdk.s3blob.application.exception.BlobNotFoundException;
import com.blcpgt.sdk.s3blob.application.exception.BlobStorageException;
import com.blcpgt.sdk.s3blob.application.exception.BlobValidationException;
import com.blcpgt.sdk.s3blob.config.S3BlobSdkProperties;
import com.blcpgt.sdk.s3blob.infra.support.BlobKeySanitizer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.util.unit.DataSize;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.AbortableInputStream;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.AbortMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CompleteMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CompleteMultipartUploadResponse;
import software.amazon.awssdk.services.s3.model.CopyObjectRequest;
import software.amazon.awssdk.services.s3.model.CopyObjectResponse;
import software.amazon.awssdk.services.s3.model.CopyObjectResult;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.CreateMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CreateMultipartUploadResponse;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectsRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectsResponse;
import software.amazon.awssdk.services.s3.model.DeletedObject;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Error;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.S3Object;
import software.amazon.awssdk.services.s3.model.UploadPartRequest;
import software.amazon.awssdk.services.s3.model.UploadPartResponse;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link S3BlobStorageOperatorImpl} 單元測試
 *
 * @author blcpgt
 * @since 1.0.0
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("S3BlobStorageOperatorImpl (單次上傳 / 自動分片 / 失敗中止 / 批次切片 / 防 OOM) 單元測試")
class S3BlobStorageOperatorImplTest {

    @Mock
    private S3Client s3Client;

    private S3BlobSdkProperties properties;
    private S3BlobStorageOperatorImpl storageOperator;

    @BeforeEach
    void setUp() {
        properties = new S3BlobSdkProperties();
        properties.setDefaultBucket("demo-bucket");
        properties.setMultipartThreshold(DataSize.ofMegabytes(10));
        properties.setMultipartPartSize(DataSize.ofMegabytes(5));
        properties.setMaxInMemoryBytes(DataSize.ofKilobytes(4));

        storageOperator = new S3BlobStorageOperatorImpl(
                s3Client,
                new BlobKeySanitizer("demo-service"),
                properties
        );
    }

    /**
     * Feature: 小檔單次 PUT 上傳與自動建桶
     * Scenario: 開啟 autoCreateBucket 且 Bucket 回 404 時自動建立 Bucket 並以單次 PutObject 完成上傳
     * Given autoCreateBucket=true，headBucket 拋 404 S3Exception，putObject 回傳 ETag
     * When 上傳 11 bytes 純文字內容至預設 Bucket
     * Then 應自動呼叫 createBucket、以完整前綴鍵名上傳並去除 ETag 外層雙引號
     */
    @Test
    @DisplayName("Feature: S3 儲存操作 - Scenario: 小檔走單次 PUT 並支援 auto-create-bucket 自動建桶")
    void shouldAutoCreateBucketAndUploadSmallObjectViaSinglePut() {
        properties.setAutoCreateBucket(true);
        when(s3Client.headBucket(any(HeadBucketRequest.class)))
                .thenThrow(S3Exception.builder().statusCode(404).message("Not Found").build());
        when(s3Client.putObject(any(PutObjectRequest.class), any(RequestBody.class)))
                .thenReturn(PutObjectResponse.builder().eTag("\"etag-small-01\"").build());

        byte[] data = "hello world".getBytes(StandardCharsets.UTF_8);
        BlobObjectMetadata meta = storageOperator.upload(
                UploadBlobCommand.ofBytes(null, "docs/hello.txt", data, "text/plain", Map.of("author", "nick")));

        verify(s3Client).createBucket(any(CreateBucketRequest.class));
        ArgumentCaptor<PutObjectRequest> reqCaptor = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(s3Client).putObject(reqCaptor.capture(), any(RequestBody.class));
        assertThat(reqCaptor.getValue().bucket()).isEqualTo("demo-bucket");
        assertThat(reqCaptor.getValue().key()).isEqualTo("demo-service/docs/hello.txt");
        assertThat(reqCaptor.getValue().metadata()).containsEntry("author", "nick");
        assertThat(meta.eTag()).isEqualTo("etag-small-01");
        assertThat(meta.size()).isEqualTo(data.length);
    }

    /**
     * Feature: 未知長度串流自動切換 S3 Multipart Upload
     * Scenario: 傳入 contentLength=-1 之串流時自動執行分片初始化、上傳與合併
     * Given createMultipartUpload 回傳 uploadId="up-001"，uploadPart 與 completeMultipartUpload 皆成功
     * When 呼叫 upload(UploadBlobCommand.ofStream(..., -1, ...))
     * Then 應呼叫 createMultipartUpload -> uploadPart -> completeMultipartUpload 並回傳正確大小
     */
    @Test
    @DisplayName("Feature: S3 儲存操作 - Scenario: 未知長度串流自動切換 Multipart Upload 並合併物件")
    void shouldUseMultipartUploadForUnknownLengthStream() {
        when(s3Client.createMultipartUpload(any(CreateMultipartUploadRequest.class)))
                .thenReturn(CreateMultipartUploadResponse.builder().uploadId("up-001").build());
        when(s3Client.uploadPart(any(UploadPartRequest.class), any(RequestBody.class)))
                .thenReturn(UploadPartResponse.builder().eTag("\"part-1-etag\"").build());
        when(s3Client.completeMultipartUpload(any(CompleteMultipartUploadRequest.class)))
                .thenReturn(CompleteMultipartUploadResponse.builder().eTag("\"final-etag\"").build());

        byte[] payload = "stream-content-payload".getBytes(StandardCharsets.UTF_8);
        BlobObjectMetadata meta = storageOperator.upload(
                UploadBlobCommand.ofStream("videos/clip.bin", new ByteArrayInputStream(payload), -1L, "application/octet-stream"));

        verify(s3Client).createMultipartUpload(any(CreateMultipartUploadRequest.class));
        verify(s3Client).uploadPart(any(UploadPartRequest.class), any(RequestBody.class));
        verify(s3Client).completeMultipartUpload(any(CompleteMultipartUploadRequest.class));
        assertThat(meta.size()).isEqualTo(payload.length);
        assertThat(meta.eTag()).isEqualTo("final-etag");
    }

    /**
     * Feature: 分片上傳中途失敗自動中止清理殘片
     * Scenario: uploadPart 拋出 S3Exception 時應自動呼叫 abortMultipartUpload 避免產生殘留費用
     * Given createMultipartUpload 成功但 uploadPart 拋出 500 S3Exception
     * When 呼叫 upload()
     * Then 應自動呼叫 abortMultipartUpload("up-fail") 並轉譯拋出 BlobStorageException
     */
    @Test
    @DisplayName("Feature: S3 儲存操作 - Scenario: Multipart 上傳中途失敗自動執行 abortMultipartUpload 清理")
    void shouldAbortMultipartUploadWhenPartUploadFails() {
        when(s3Client.createMultipartUpload(any(CreateMultipartUploadRequest.class)))
                .thenReturn(CreateMultipartUploadResponse.builder().uploadId("up-fail").build());
        when(s3Client.uploadPart(any(UploadPartRequest.class), any(RequestBody.class)))
                .thenThrow(S3Exception.builder().statusCode(500).message("Internal Error").build());

        UploadBlobCommand cmd = UploadBlobCommand.ofStream(
                "videos/fail.bin", new ByteArrayInputStream("abc".getBytes(StandardCharsets.UTF_8)), -1L, null);

        assertThatThrownBy(() -> storageOperator.upload(cmd))
                .isInstanceOf(BlobStorageException.class);

        ArgumentCaptor<AbortMultipartUploadRequest> abortCaptor = ArgumentCaptor.forClass(AbortMultipartUploadRequest.class);
        verify(s3Client).abortMultipartUpload(abortCaptor.capture());
        assertThat(abortCaptor.getValue().uploadId()).isEqualTo("up-fail");
    }

    /**
     * Feature: 串流下載、404 異常轉譯與 downloadAsBytes 防 OOM 上限保護
     * Scenario: 正常串流下載可讀取完整位元組；物件不存在拋 BlobNotFoundException；大於上限拋 BlobValidationException
     * Given maxInMemoryBytes=4KB
     * When 依序測試正常下載、NoSuchKeyException 與 8KB 物件之 downloadAsBytes
     * Then 應各自回傳正確內容、拋出 BlobNotFoundException (404) 與 BlobValidationException (400)
     */
    @Test
    @DisplayName("Feature: S3 儲存操作 - Scenario: 串流下載、404 異常轉譯與 downloadAsBytes 防 OOM 護欄")
    void shouldDownloadStreamTranslateNotFoundAndEnforceInMemoryLimit() throws Exception {
        byte[] smallBytes = "ok-content".getBytes(StandardCharsets.UTF_8);
        GetObjectResponse smallResp = GetObjectResponse.builder()
                .contentLength((long) smallBytes.length)
                .contentType("text/plain")
                .eTag("\"etag-dl\"")
                .lastModified(Instant.now())
                .build();
        when(s3Client.getObject(any(GetObjectRequest.class)))
                .thenReturn(new ResponseInputStream<>(smallResp, AbortableInputStream.create(new ByteArrayInputStream(smallBytes))));

        try (BlobObjectStream stream = storageOperator.download("docs/ok.txt")) {
            assertThat(stream.getMetadata().eTag()).isEqualTo("etag-dl");
            assertThat(stream.getInputStream().readAllBytes()).isEqualTo(smallBytes);
        }

        // NoSuchKey -> BlobNotFoundException (404)
        when(s3Client.getObject(any(GetObjectRequest.class)))
                .thenThrow(NoSuchKeyException.builder().message("NoSuchKey").build());
        assertThatThrownBy(() -> storageOperator.download("docs/missing.txt"))
                .isInstanceOf(BlobNotFoundException.class)
                .extracting("code")
                .isEqualTo(404);

        // 超過 4KB 上限 -> BlobValidationException (400)
        GetObjectResponse oversizedResp = GetObjectResponse.builder().contentLength(8192L).build();
        when(s3Client.getObject(any(GetObjectRequest.class)))
                .thenReturn(new ResponseInputStream<>(oversizedResp, AbortableInputStream.create(new ByteArrayInputStream(new byte[8192]))));
        assertThatThrownBy(() -> storageOperator.downloadAsBytes("docs/too-big.bin"))
                .isInstanceOf(BlobValidationException.class);
    }

    /**
     * Feature: 批次刪除自動依 S3 1000 筆上限切片
     * Scenario: 傳入 2,500 個物件鍵進行 deleteBatch，自動切成 3 批 (1000 + 1000 + 500) 送出
     * Given 2,500 個唯一物件鍵
     * When 呼叫 deleteBatch()
     * Then 應呼叫 S3 deleteObjects 恰好 3 次，且回傳總刪除筆數 2500
     */
    @Test
    @DisplayName("Feature: S3 儲存操作 - Scenario: deleteBatch 2,500 筆自動依 S3 1,000 上限分 3 批送出")
    void shouldChunkDeleteBatchEvery1000Keys() {
        List<String> keys = IntStream.range(0, 2500).mapToObj(i -> "batch/file-" + i + ".txt").toList();
        when(s3Client.deleteObjects(any(DeleteObjectsRequest.class))).thenAnswer(inv -> {
            DeleteObjectsRequest req = inv.getArgument(0);
            List<DeletedObject> deleted = req.delete().objects().stream()
                    .map(id -> DeletedObject.builder().key(id.key()).build())
                    .toList();
            return DeleteObjectsResponse.builder().deleted(deleted).build();
        });

        long totalDeleted = storageOperator.deleteBatch(keys);

        assertThat(totalDeleted).isEqualTo(2500L);
        verify(s3Client, times(3)).deleteObjects(any(DeleteObjectsRequest.class));
    }

    /**
     * Feature: stat / exists、伺服器端 copy 與前綴列舉 listObjects
     * Scenario: 驗證物件存在檢查、複製回傳中繼資料與 ListObjectsV2 映射
     * Given headObject、copyObject 與 listObjectsV2 各自回傳有效資料
     * When 呼叫 stat / exists / copy / listObjects
     * Then 應回傳對應純 Java 契約物件，且 404 時 exists 回傳 false
     */
    @Test
    @DisplayName("Feature: S3 儲存操作 - Scenario: 驗證 stat / exists、copy 與 listObjects 正常運作")
    void shouldSupportStatExistsCopyAndListObjects() {
        when(s3Client.headObject(any(HeadObjectRequest.class)))
                .thenReturn(HeadObjectResponse.builder().contentLength(128L).contentType("application/pdf").eTag("\"e1\"").build())
                .thenThrow(S3Exception.builder().statusCode(404).message("Not Found").build());

        Optional<BlobObjectMetadata> found = storageOperator.stat("docs/a.pdf");
        assertThat(found).isPresent();
        assertThat(found.get().size()).isEqualTo(128L);
        assertThat(storageOperator.exists("docs/missing.pdf")).isFalse();

        when(s3Client.copyObject(any(CopyObjectRequest.class)))
                .thenReturn(CopyObjectResponse.builder()
                        .copyObjectResult(CopyObjectResult.builder().eTag("\"copied-etag\"").lastModified(Instant.now()).build())
                        .build());
        when(s3Client.headObject(any(HeadObjectRequest.class)))
                .thenReturn(HeadObjectResponse.builder().contentLength(128L).contentType("application/pdf").eTag("\"copied-etag\"").build());
        BlobObjectMetadata copied = storageOperator.copy(null, "docs/a.pdf", null, "docs/b.pdf");
        assertThat(copied.objectKey()).isEqualTo("demo-service/docs/b.pdf");
        assertThat(copied.eTag()).isEqualTo("copied-etag");

        when(s3Client.listObjectsV2(any(ListObjectsV2Request.class)))
                .thenReturn(ListObjectsV2Response.builder()
                        .contents(S3Object.builder().key("demo-service/docs/a.pdf").size(128L).eTag("\"e1\"").lastModified(Instant.now()).build())
                        .build());
        List<BlobObjectSummary> list = storageOperator.listObjects("docs", 10);
        assertThat(list).hasSize(1);
        assertThat(list.get(0).objectKey()).isEqualTo("demo-service/docs/a.pdf");
    }

    /**
     * Feature: 單筆刪除、小檔位元組下載與批次刪除邊界分支
     * Scenario: 驗證 delete 預設重載、downloadAsBytes 正常與串流超限、deleteBatch 空清單與部分失敗異常
     * Given S3Client 回傳正常小檔、未知長度超限串流與批次刪除錯誤回應
     * When 呼叫 delete()、downloadAsBytes() 與 deleteBatch()
     * Then 應正確執行單筆刪除、回傳小檔位元組、攔截串流超限與回報批次刪除異常
     */
    @Test
    @DisplayName("Feature: S3 儲存操作 - Scenario: delete、downloadAsBytes 正常/串流超限與 deleteBatch 錯誤處理")
    void shouldHandleDeleteDownloadAsBytesAndBatchDeleteEdgeCases() {
        storageOperator.delete("docs/old.txt");
        verify(s3Client).deleteObject(any(DeleteObjectRequest.class));

        byte[] small = "abc".getBytes(StandardCharsets.UTF_8);
        when(s3Client.getObject(any(GetObjectRequest.class)))
                .thenReturn(new ResponseInputStream<>(
                        GetObjectResponse.builder().contentLength((long) small.length).build(),
                        AbortableInputStream.create(new ByteArrayInputStream(small))))
                .thenReturn(new ResponseInputStream<>(
                        GetObjectResponse.builder().contentLength(-1L).build(),
                        AbortableInputStream.create(new ByteArrayInputStream(new byte[5000]))));

        assertThat(storageOperator.downloadAsBytes("docs/small.txt")).isEqualTo(small);
        assertThatThrownBy(() -> storageOperator.downloadAsBytes("docs/unknown-big.bin"))
                .isInstanceOf(BlobValidationException.class);

        assertThat(storageOperator.deleteBatch(List.of())).isZero();
        when(s3Client.deleteObjects(any(DeleteObjectsRequest.class)))
                .thenReturn(DeleteObjectsResponse.builder()
                        .errors(S3Error.builder().key("k1").message("AccessDenied").build())
                        .build());
        assertThatThrownBy(() -> storageOperator.deleteBatch(List.of("k1")))
                .isInstanceOf(BlobStorageException.class);
    }

    /**
     * Feature: Bucket 不存在 (NoSuchBucket)、連線異常與邊界參數校驗
     * Scenario: 驗證 NoSuchBucketException 轉譯為 BlobBucketNotFoundException (404)、空串流分片退回單次 PUT 與非法參數攔截
     * Given S3Client 拋出 NoSuchBucketException 與 SdkClientException
     * When 呼叫 upload / download / stat / delete / copy / listObjects
     * Then 應準確轉譯為 BlobBucketNotFoundException、BlobStorageException 與 BlobValidationException
     */
    @Test
    @DisplayName("Feature: S3 儲存操作 - Scenario: NoSuchBucketException (404)、連線異常與空串流分片退避驗證")
    void shouldTranslateBucketNotFoundSdkErrorsAndEmptyMultipartStream() {
        // 空串流走 Multipart -> 自動 abort 並退回單次空 PUT
        when(s3Client.createMultipartUpload(any(CreateMultipartUploadRequest.class)))
                .thenReturn(CreateMultipartUploadResponse.builder().uploadId("up-empty").build());
        when(s3Client.putObject(any(PutObjectRequest.class), any(RequestBody.class)))
                .thenReturn(PutObjectResponse.builder().eTag("\"empty-etag\"").build());
        BlobObjectMetadata emptyMeta = storageOperator.upload(
                UploadBlobCommand.ofStream("docs/empty.txt", new ByteArrayInputStream(new byte[0]), -1L, "text/plain"));
        verify(s3Client).abortMultipartUpload(any(AbortMultipartUploadRequest.class));
        assertThat(emptyMeta.size()).isZero();

        // NoSuchBucketException -> BlobBucketNotFoundException (404)
        when(s3Client.getObject(any(GetObjectRequest.class)))
                .thenThrow(NoSuchBucketException.builder().message("NoSuchBucket").build());
        assertThatThrownBy(() -> storageOperator.download("missing-bucket", "a.txt"))
                .isInstanceOf(BlobBucketNotFoundException.class)
                .satisfies(ex -> {
                    BlobBucketNotFoundException bEx = (BlobBucketNotFoundException) ex;
                    assertThat(bEx.getBucket()).isEqualTo("missing-bucket");
                    assertThat(bEx.getCode()).isEqualTo(404);
                });

        when(s3Client.headObject(any(HeadObjectRequest.class)))
                .thenThrow(NoSuchBucketException.builder().message("NoSuchBucket").build());
        assertThatThrownBy(() -> storageOperator.stat("missing-bucket", "a.txt"))
                .isInstanceOf(BlobBucketNotFoundException.class);

        when(s3Client.deleteObject(any(DeleteObjectRequest.class)))
                .thenThrow(NoSuchBucketException.builder().message("NoSuchBucket").build());
        assertThatThrownBy(() -> storageOperator.delete("missing-bucket", "a.txt"))
                .isInstanceOf(BlobBucketNotFoundException.class);

        when(s3Client.listObjectsV2(any(ListObjectsV2Request.class)))
                .thenThrow(NoSuchBucketException.builder().message("NoSuchBucket").build());
        assertThatThrownBy(() -> storageOperator.listObjects("missing-bucket", "", 10))
                .isInstanceOf(BlobBucketNotFoundException.class);

        when(s3Client.copyObject(any(CopyObjectRequest.class)))
                .thenThrow(NoSuchKeyException.builder().message("NoSuchKey").build());
        assertThatThrownBy(() -> storageOperator.copy(null, "no.txt", null, "dst.txt"))
                .isInstanceOf(BlobNotFoundException.class)
                .satisfies(ex -> {
                    BlobNotFoundException nEx = (BlobNotFoundException) ex;
                    assertThat(nEx.getBucket()).isEqualTo("demo-bucket");
                    assertThat(nEx.getObjectKey()).isEqualTo("demo-service/no.txt");
                });

        // SdkClientException -> BlobStorageException (503)
        when(s3Client.putObject(any(PutObjectRequest.class), any(RequestBody.class)))
                .thenThrow(SdkClientException.create("network down"));
        assertThatThrownBy(() -> storageOperator.upload(UploadBlobCommand.ofBytes("docs/net.txt", new byte[]{1}, "text/plain")))
                .isInstanceOf(BlobStorageException.class);

        // 非法 maxKeys 與缺少 defaultBucket -> BlobValidationException
        assertThatThrownBy(() -> storageOperator.listObjects("docs", 0))
                .isInstanceOf(BlobValidationException.class);
        properties.setDefaultBucket("");
        assertThatThrownBy(() -> storageOperator.exists("docs/a.txt"))
                .isInstanceOf(BlobValidationException.class);
    }
}
