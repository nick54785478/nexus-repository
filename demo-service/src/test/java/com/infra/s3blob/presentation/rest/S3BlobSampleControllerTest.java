package com.infra.s3blob.presentation.rest;

import com.blcpgt.sdk.s3blob.application.exception.BlobNotFoundException;
import com.blcpgt.sdk.web.infra.advice.GlobalExceptionHandler;
import com.infra.s3blob.application.contract.BlobGottenResult;
import com.infra.s3blob.application.contract.PresignedUrlGottenResult;
import com.infra.s3blob.application.contract.S3BlobSdkStatusGottenResult;
import com.infra.s3blob.application.port.in.CopyBlobUseCase;
import com.infra.s3blob.application.port.in.DeleteBlobUseCase;
import com.infra.s3blob.application.port.in.DownloadBlobUseCase;
import com.infra.s3blob.application.port.in.GeneratePresignedUrlUseCase;
import com.infra.s3blob.application.port.in.GetBlobMetadataUseCase;
import com.infra.s3blob.application.port.in.GetS3BlobSdkStatusUseCase;
import com.infra.s3blob.application.port.in.ListBlobsUseCase;
import com.infra.s3blob.application.port.in.UploadBlobUseCase;
import com.infra.s3blob.presentation.assembler.S3BlobResourceAssembler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link S3BlobSampleController} 表現層 MockMvc 單元測試
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("S3BlobSampleController 單元測試 (com.infra.s3blob)")
class S3BlobSampleControllerTest {

    @Mock
    private UploadBlobUseCase uploadBlobUseCase;
    @Mock
    private DownloadBlobUseCase downloadBlobUseCase;
    @Mock
    private GetBlobMetadataUseCase getBlobMetadataUseCase;
    @Mock
    private ListBlobsUseCase listBlobsUseCase;
    @Mock
    private CopyBlobUseCase copyBlobUseCase;
    @Mock
    private DeleteBlobUseCase deleteBlobUseCase;
    @Mock
    private GeneratePresignedUrlUseCase generatePresignedUrlUseCase;
    @Mock
    private GetS3BlobSdkStatusUseCase getS3BlobSdkStatusUseCase;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        S3BlobSampleController controller = new S3BlobSampleController(
                uploadBlobUseCase, downloadBlobUseCase, getBlobMetadataUseCase,
                listBlobsUseCase, copyBlobUseCase, deleteBlobUseCase,
                generatePresignedUrlUseCase, getS3BlobSdkStatusUseCase,
                new S3BlobResourceAssembler());
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    /**
     * Feature: 查詢 SDK 裝配狀態 API
     * Scenario: 呼叫 GET /api/v1/s3blob-sample/status 回傳標準 ApiResponse 200
     * Given GetS3BlobSdkStatusUseCase 回傳有效裝配狀態
     * When 發送 GET /api/v1/s3blob-sample/status
     * Then 回傳 HTTP 200 與 defaultBucket="demo-bucket"
     */
    @Test
    @DisplayName("Feature: S3BlobSampleController - Scenario: GET /status 正確回傳裝配狀態")
    void shouldReturnSdkStatus() throws Exception {
        when(getS3BlobSdkStatusUseCase.getStatus()).thenReturn(new S3BlobSdkStatusGottenResult(
                true, "demo-bucket", "demo-service", "http://localhost:9000", "http://localhost:9000",
                "us-east-1", true, true, true, "10MB",
                "S3BlobStorageOperatorImpl", "S3BlobPresignOperatorImpl", "DateUuidBlobKeyNamingStrategy"));

        mockMvc.perform(get("/api/v1/s3blob-sample/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.defaultBucket").value("demo-bucket"))
                .andExpect(jsonPath("$.data.pathStyleAccess").value(true));
    }

    /**
     * Feature: 純文字上傳與直傳預簽名 API
     * Scenario: 呼叫 POST /objects/text 與 POST /presign/upload 皆正確回傳 200
     * Given UploadBlobUseCase 與 GeneratePresignedUrlUseCase 回傳成功結果
     * When 發送 JSON 請求至對應端點
     * Then 應回傳 HTTP 200 與預期物件鍵及預簽名資訊
     */
    @Test
    @DisplayName("Feature: S3BlobSampleController - Scenario: POST /objects/text 與 /presign/upload 正常運作")
    void shouldUploadTextAndGeneratePresignedUpload() throws Exception {
        when(uploadBlobUseCase.uploadText(any())).thenReturn(new BlobGottenResult(
                "demo-bucket", "demo-service/notes/a.txt", 11L, "text/plain; charset=utf-8",
                "etag-abc", Instant.now(), Map.of()));
        when(generatePresignedUrlUseCase.presignUpload(any())).thenReturn(new PresignedUrlGottenResult(
                "http://localhost:9000/demo-bucket/p?sig=1", "PUT", "demo-bucket",
                "demo-service/direct/p.txt", Instant.now(), Map.of("Content-Type", "text/plain")));

        mockMvc.perform(post("/api/v1/s3blob-sample/objects/text")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"directory\":\"notes\",\"filename\":\"a.txt\",\"content\":\"hello world\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.objectKey").value("demo-service/notes/a.txt"))
                .andExpect(jsonPath("$.data.eTag").value("etag-abc"));

        mockMvc.perform(post("/api/v1/s3blob-sample/presign/upload")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"directory\":\"direct\",\"originalFilename\":\"p.txt\",\"contentType\":\"text/plain\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.httpMethod").value("PUT"))
                .andExpect(jsonPath("$.data.requiredHeaders['Content-Type']").value("text/plain"));
    }

    /**
     * Feature: 物件不存在自動映射 HTTP 404
     * Scenario: 查詢不存在物件鍵觸發 BlobNotFoundException，由 GlobalExceptionHandler 動態映射為 HTTP 404
     * Given GetBlobMetadataUseCase 拋出 BlobNotFoundException
     * When 發送 GET /api/v1/s3blob-sample/objects/metadata?objectKey=missing.txt
     * Then 應回傳 HTTP 404 與 ApiResponse code=404
     */
    @Test
    @DisplayName("Feature: S3BlobSampleController - Scenario: 查無物件由 GlobalExceptionHandler 動態映射 HTTP 404")
    void shouldReturnHttp404WhenBlobNotFound() throws Exception {
        when(getBlobMetadataUseCase.getMetadata(any()))
                .thenThrow(new BlobNotFoundException("demo-bucket", "demo-service/missing.txt"));

        mockMvc.perform(get("/api/v1/s3blob-sample/objects/metadata").param("objectKey", "missing.txt"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
    }
}
