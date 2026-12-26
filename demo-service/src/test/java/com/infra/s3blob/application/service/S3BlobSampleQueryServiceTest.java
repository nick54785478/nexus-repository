package com.infra.s3blob.application.service;

import com.blcpgt.sdk.s3blob.application.exception.BlobNotFoundException;
import com.infra.s3blob.application.contract.BlobGottenResult;
import com.infra.s3blob.application.contract.BlobSearchedResult;
import com.infra.s3blob.application.contract.BlobStreamGottenResult;
import com.infra.s3blob.application.contract.DownloadBlobQuery;
import com.infra.s3blob.application.contract.GetBlobMetadataQuery;
import com.infra.s3blob.application.contract.ListBlobsQuery;
import com.infra.s3blob.application.contract.S3BlobSdkStatusGottenResult;
import com.infra.s3blob.application.port.out.S3BlobSampleGatewayPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/**
 * {@link S3BlobSampleQueryService} 單元測試 (CQRS Query Side)
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("S3BlobSampleQueryService UseCase 單元測試 (CQRS Query Side)")
class S3BlobSampleQueryServiceTest {

    @Mock
    private S3BlobSampleGatewayPort gatewayPort;

    private S3BlobSampleQueryService queryService;

    @BeforeEach
    void setUp() {
        queryService = new S3BlobSampleQueryService(gatewayPort);
    }

    /**
     * Feature: 查詢物件中繼資料用例 (GetBlobMetadataUseCase)
     * Scenario: 物件存在時回傳中繼資料；不存在時拋出 BlobNotFoundException (404)
     * Given gatewayPort.stat 依序回傳有效資料與 Optional.empty()
     * When 呼叫 getMetadata()
     * Then 存在時回傳 BlobGottenResult，不存在時應拋出 BlobNotFoundException (code=404)
     */
    @Test
    @DisplayName("Feature: GetBlobMetadataUseCase - Scenario: 查詢中繼資料與不存在時拋出 404 BlobNotFoundException")
    void shouldGetMetadataOrThrowNotFoundException() {
        BlobGottenResult found = new BlobGottenResult(
                "demo-bucket", "demo-service/notes/a.txt", 12L, "text/plain", "e1", Instant.now(), Map.of());
        when(gatewayPort.stat("notes/a.txt")).thenReturn(Optional.of(found));
        when(gatewayPort.stat("notes/missing.txt")).thenReturn(Optional.empty());
        when(gatewayPort.getSdkStatus()).thenReturn(sampleStatus());

        assertThat(queryService.getMetadata(new GetBlobMetadataQuery("notes/a.txt")).size()).isEqualTo(12L);
        assertThatThrownBy(() -> queryService.getMetadata(new GetBlobMetadataQuery("notes/missing.txt")))
                .isInstanceOf(BlobNotFoundException.class)
                .extracting("code")
                .isEqualTo(404);
    }

    /**
     * Feature: 串流下載、列舉與 SDK 狀態查詢用例 (DownloadBlobUseCase / ListBlobsUseCase / GetS3BlobSdkStatusUseCase)
     * Scenario: 驗證串流下載回傳內容、列舉上限護欄與 SDK 狀態查詢
     * Given gatewayPort 提供 download、list 與 getSdkStatus
     * When 呼叫 download()、list(maxKeys=0 應自動套用預設 50) 與 getStatus()
     * Then 皆應回傳預期結果
     */
    @Test
    @DisplayName("Feature: Download / List / Status UseCase - Scenario: 串流下載、列表預設筆數與 SDK 狀態查詢")
    void shouldDownloadListAndGetSdkStatus() throws Exception {
        BlobGottenResult meta = new BlobGottenResult(
                "demo-bucket", "demo-service/notes/a.txt", 2L, "text/plain", "e1", Instant.now(), Map.of());
        when(gatewayPort.download("notes/a.txt"))
                .thenReturn(new BlobStreamGottenResult(meta, new ByteArrayInputStream("ok".getBytes(StandardCharsets.UTF_8))));
        when(gatewayPort.list("notes", 50))
                .thenReturn(List.of(new BlobSearchedResult("demo-bucket", "demo-service/notes/a.txt", 2L, "e1", Instant.now())));
        when(gatewayPort.getSdkStatus()).thenReturn(sampleStatus());

        try (BlobStreamGottenResult stream = queryService.download(new DownloadBlobQuery("notes/a.txt"))) {
            assertThat(new String(stream.getInputStream().readAllBytes(), StandardCharsets.UTF_8)).isEqualTo("ok");
        }
        assertThat(queryService.list(new ListBlobsQuery("notes", 0))).hasSize(1);
        assertThat(queryService.getStatus().defaultBucket()).isEqualTo("demo-bucket");
    }

    private S3BlobSdkStatusGottenResult sampleStatus() {
        return new S3BlobSdkStatusGottenResult(
                true, "demo-bucket", "demo-service", "http://localhost:9000", "http://localhost:9000",
                "us-east-1", true, true, true, "10MB",
                "S3BlobStorageOperatorImpl", "S3BlobPresignOperatorImpl", "DateUuidBlobKeyNamingStrategy");
    }
}
