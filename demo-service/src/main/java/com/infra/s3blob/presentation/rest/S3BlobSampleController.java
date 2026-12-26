package com.infra.s3blob.presentation.rest;

import com.blcpgt.sdk.core.constant.TraceConstants;
import com.blcpgt.sdk.core.model.ApiResponse;
import com.blcpgt.sdk.s3blob.application.exception.BlobStorageException;
import com.blcpgt.sdk.s3blob.application.exception.BlobValidationException;
import com.infra.s3blob.application.contract.BlobGottenResult;
import com.infra.s3blob.application.contract.BlobStreamGottenResult;
import com.infra.s3blob.application.port.in.CopyBlobUseCase;
import com.infra.s3blob.application.port.in.DeleteBlobUseCase;
import com.infra.s3blob.application.port.in.DownloadBlobUseCase;
import com.infra.s3blob.application.port.in.GeneratePresignedUrlUseCase;
import com.infra.s3blob.application.port.in.GetBlobMetadataUseCase;
import com.infra.s3blob.application.port.in.GetS3BlobSdkStatusUseCase;
import com.infra.s3blob.application.port.in.ListBlobsUseCase;
import com.infra.s3blob.application.port.in.UploadBlobUseCase;
import com.infra.s3blob.presentation.assembler.S3BlobResourceAssembler;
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
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * S3Blob 子模組展示 REST 控制器 (Presentation Layer — Inbound Adapter)
 * <p>
 * <b>【六角形架構邊界】</b><br>
 * 僅注入單一職責入站用例 ({@code ...UseCase}) 與表現層轉換器 {@link S3BlobResourceAssembler}，
 * 展示 {@code blcpgt-infra-starter-s3blob} 完整能力：文字／二進位大檔上傳、串流下載、中繼查詢、
 * 伺服器端複製、單筆與批次刪除、以及內外網分離預簽名直傳／下載。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@RestController
@RequestMapping("/api/v1/s3blob-sample")
@Tag(name = "S3Blob 子模組驗證 API", description = "展示 blcpgt-infra-starter-s3blob 跨 S3 中間件儲存、自動分片、串流下載與預簽名直傳")
public class S3BlobSampleController {

    private final UploadBlobUseCase uploadBlobUseCase;
    private final DownloadBlobUseCase downloadBlobUseCase;
    private final GetBlobMetadataUseCase getBlobMetadataUseCase;
    private final ListBlobsUseCase listBlobsUseCase;
    private final CopyBlobUseCase copyBlobUseCase;
    private final DeleteBlobUseCase deleteBlobUseCase;
    private final GeneratePresignedUrlUseCase generatePresignedUrlUseCase;
    private final GetS3BlobSdkStatusUseCase getS3BlobSdkStatusUseCase;
    private final S3BlobResourceAssembler assembler;

    /**
     * 建構 S3Blob Sample REST 控制器
     *
     * @param uploadBlobUseCase           上傳用例
     * @param downloadBlobUseCase         下載用例
     * @param getBlobMetadataUseCase      中繼資料查詢用例
     * @param listBlobsUseCase            前綴列舉用例
     * @param copyBlobUseCase             伺服器端複製用例
     * @param deleteBlobUseCase           刪除用例
     * @param generatePresignedUrlUseCase 預簽名簽發用例
     * @param getS3BlobSdkStatusUseCase   SDK 狀態查詢用例
     * @param assembler                   表現層防腐轉換器
     */
    public S3BlobSampleController(
            UploadBlobUseCase uploadBlobUseCase,
            DownloadBlobUseCase downloadBlobUseCase,
            GetBlobMetadataUseCase getBlobMetadataUseCase,
            ListBlobsUseCase listBlobsUseCase,
            CopyBlobUseCase copyBlobUseCase,
            DeleteBlobUseCase deleteBlobUseCase,
            GeneratePresignedUrlUseCase generatePresignedUrlUseCase,
            GetS3BlobSdkStatusUseCase getS3BlobSdkStatusUseCase,
            S3BlobResourceAssembler assembler) {
        this.uploadBlobUseCase = uploadBlobUseCase;
        this.downloadBlobUseCase = downloadBlobUseCase;
        this.getBlobMetadataUseCase = getBlobMetadataUseCase;
        this.listBlobsUseCase = listBlobsUseCase;
        this.copyBlobUseCase = copyBlobUseCase;
        this.deleteBlobUseCase = deleteBlobUseCase;
        this.generatePresignedUrlUseCase = generatePresignedUrlUseCase;
        this.getS3BlobSdkStatusUseCase = getS3BlobSdkStatusUseCase;
        this.assembler = assembler;
    }

    /**
     * 查詢當前 S3Blob SDK 裝配與配置狀態
     *
     * @return 標準成功回應包裝之 SDK 狀態載體
     */
    @GetMapping("/status")
    @Operation(summary = "查詢 S3Blob SDK 裝配狀態", description = "檢視 endpoint、publicEndpoint、pathStyleAccess、checksum 模式與三大 Port 實作類別")
    public ApiResponse<S3BlobSdkStatusRetrievedResource> getStatus() {
        return ApiResponse.success(
                assembler.toStatusResource(getS3BlobSdkStatusUseCase.getStatus()),
                currentTraceId()
        );
    }

    /**
     * 上傳純文字／JSON 內容至 S3 儲存
     *
     * @param resource 上傳請求載體
     * @return 上傳後物件中繼資料
     */
    @PostMapping("/objects/text")
    @Operation(summary = "上傳純文字／JSON 檔案", description = "自動透過 BlobKeyNamingStrategy 產生日期分層 + UUID 鍵名並寫入 S3")
    public ApiResponse<BlobUploadedResource> uploadText(@RequestBody UploadTextBlobResource resource) {
        BlobGottenResult result = uploadBlobUseCase.uploadText(assembler.toCommand(resource));
        return ApiResponse.success(assembler.toUploadedResource(result), currentTraceId());
    }

    /**
     * 上傳任意二進位檔案（大於分片閾值時自動走 S3 Multipart Upload）
     *
     * @param file      Spring MVC Multipart 檔案
     * @param directory 業務分類目錄（預設 {@code uploads}）
     * @return 上傳後物件中繼資料
     */
    @PostMapping(value = "/objects/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "上傳二進位檔案（大檔自動分片）", description = "超過 multipart-threshold (預設 10MB) 時自動切換 S3 Multipart Upload")
    public ApiResponse<BlobUploadedResource> uploadFile(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "directory", defaultValue = "uploads") String directory) {
        if (file == null || file.isEmpty()) {
            throw new BlobValidationException("上傳檔案 (file) 不得為空");
        }
        try (InputStream inputStream = file.getInputStream()) {
            BlobGottenResult result = uploadBlobUseCase.uploadStream(
                    assembler.toStreamCommand(
                            directory,
                            file.getOriginalFilename(),
                            file.getContentType(),
                            file.getSize(),
                            inputStream
                    )
            );
            return ApiResponse.success(assembler.toUploadedResource(result), currentTraceId());
        } catch (IOException ex) {
            throw new BlobStorageException("讀取上傳檔案串流失敗: " + ex.getMessage(), ex);
        }
    }

    /**
     * 查詢物件中繼資料（HEAD Object，不存在時自動回 404）
     *
     * @param objectKey 物件鍵名
     * @return 物件中繼資料
     */
    @GetMapping("/objects/metadata")
    @Operation(summary = "查詢物件中繼資料 (HEAD)", description = "查詢檔案大小、MIME、ETag 與自訂中繼資料；不存在時自動回傳 HTTP 404")
    public ApiResponse<BlobRetrievedResource> getMetadata(@RequestParam("objectKey") String objectKey) {
        BlobGottenResult result = getBlobMetadataUseCase.getMetadata(assembler.toMetadataQuery(objectKey));
        return ApiResponse.success(assembler.toRetrievedResource(result), currentTraceId());
    }

    /**
     * 串流下載目標物件（零全檔載入記憶體，安全關閉底層 S3 連線）
     *
     * @param objectKey 物件鍵名
     * @return 二進位串流回應
     */
    @GetMapping("/objects/download")
    @Operation(summary = "串流下載物件", description = "以 StreamingResponseBody 直接轉發 S3 資料串流並安全關閉底層連線")
    public ResponseEntity<StreamingResponseBody> download(@RequestParam("objectKey") String objectKey) {
        BlobStreamGottenResult streamResult = downloadBlobUseCase.download(assembler.toDownloadQuery(objectKey));
        BlobGottenResult meta = streamResult.getMetadata();

        MediaType mediaType = parseMediaTypeSafely(meta.contentType());
        ResponseEntity.BodyBuilder builder = ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.ETAG, meta.eTag() != null ? "\"" + meta.eTag() + "\"" : "");
        if (meta.size() >= 0) {
            builder.contentLength(meta.size());
        }

        StreamingResponseBody body = outputStream -> {
            try (BlobStreamGottenResult autoClose = streamResult) {
                autoClose.getInputStream().transferTo(outputStream);
            }
        };
        return builder.body(body);
    }

    /**
     * 依前綴列舉物件摘要清單
     *
     * @param prefix  查詢前綴（選填）
     * @param maxKeys 筆數上限（預設 50）
     * @return 物件摘要清單
     */
    @GetMapping("/objects")
    @Operation(summary = "依前綴列舉物件清單", description = "呼叫 S3 ListObjectsV2 列舉服務命名空間下符合前綴之物件")
    public ApiResponse<List<BlobListedResource>> listObjects(
            @RequestParam(value = "prefix", required = false, defaultValue = "") String prefix,
            @RequestParam(value = "maxKeys", defaultValue = "50") int maxKeys) {
        List<BlobListedResource> listed = assembler.toListedResources(
                listBlobsUseCase.list(assembler.toListQuery(prefix, maxKeys)));
        return ApiResponse.success(listed, currentTraceId());
    }

    /**
     * 伺服器端複製物件
     *
     * @param resource 複製請求載體
     * @return 目標物件中繼資料
     */
    @PostMapping("/objects/copy")
    @Operation(summary = "伺服器端複製物件", description = "於 S3 儲存端內部完成複製，資料不經過應用程式記憶體")
    public ApiResponse<BlobUploadedResource> copy(@RequestBody CopyBlobResource resource) {
        BlobGottenResult result = copyBlobUseCase.copy(assembler.toCommand(resource));
        return ApiResponse.success(assembler.toUploadedResource(result), currentTraceId());
    }

    /**
     * 刪除單一物件（冪等）
     *
     * @param objectKey 物件鍵名
     * @return 刪除確認訊息
     */
    @DeleteMapping("/objects")
    @Operation(summary = "刪除單一物件", description = "冪等刪除指定物件鍵")
    public ApiResponse<String> delete(@RequestParam("objectKey") String objectKey) {
        deleteBlobUseCase.delete(assembler.toDeleteCommand(objectKey));
        return ApiResponse.success("已刪除物件: " + objectKey, currentTraceId());
    }

    /**
     * 批次刪除多個物件（超過 1,000 筆由 SDK 自動切片）
     *
     * @param resource 批次刪除請求載體
     * @return 批次刪除統計
     */
    @PostMapping("/objects/batch-delete")
    @Operation(summary = "批次刪除多個物件", description = "依 S3 協議每 1,000 筆自動切片批次刪除")
    public ApiResponse<BlobBatchDeletedResource> deleteBatch(@RequestBody DeleteBatchBlobsResource resource) {
        return ApiResponse.success(
                assembler.toBatchDeletedResource(deleteBlobUseCase.deleteBatch(assembler.toCommand(resource))),
                currentTraceId()
        );
    }

    /**
     * 簽發短期下載預簽名網址
     *
     * @param resource 下載預簽名請求載體
     * @return 預簽名下載網址
     */
    @PostMapping("/presign/download")
    @Operation(summary = "簽發短期下載預簽名 URL", description = "支援瀏覽器中文另存檔名 (RFC 5987 Content-Disposition)")
    public ApiResponse<PresignedUrlCreatedResource> presignDownload(
            @RequestBody CreatePresignedDownloadResource resource) {
        return ApiResponse.success(
                assembler.toPresignedResource(generatePresignedUrlUseCase.presignDownload(assembler.toCommand(resource))),
                currentTraceId()
        );
    }

    /**
     * 簽發前端／App 直傳 PUT 預簽名網址
     *
     * @param resource 直傳預簽名請求載體
     * @return 預簽名直傳網址與必帶標頭
     */
    @PostMapping("/presign/upload")
    @Operation(summary = "簽發前端直傳 PUT 預簽名 URL", description = "回傳直傳網址與 requiredHeaders，讓前端免經 Java 後端直接寫入 S3")
    public ApiResponse<PresignedUrlCreatedResource> presignUpload(
            @RequestBody CreatePresignedUploadResource resource) {
        return ApiResponse.success(
                assembler.toPresignedResource(generatePresignedUrlUseCase.presignUpload(assembler.toCommand(resource))),
                currentTraceId()
        );
    }

    /**
     * 安全解析 MIME 類型，若非法或為空則退回 {@link MediaType#APPLICATION_OCTET_STREAM}
     *
     * @param rawContentType 原始 MIME 字串
     * @return 合法之 {@link MediaType}
     */
    private MediaType parseMediaTypeSafely(String rawContentType) {
        if (rawContentType == null || rawContentType.isBlank()) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
        try {
            return MediaType.parseMediaType(rawContentType);
        } catch (IllegalArgumentException ex) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }

    /**
     * 取得當前請求鏈路 TraceId
     *
     * @return MDC 中之 TraceId
     */
    private String currentTraceId() {
        return MDC.get(TraceConstants.MDC_TRACE_ID_KEY);
    }
}
