package com.infra.s3blob.application.service;

import com.infra.s3blob.application.contract.BlobBatchDeletedResult;
import com.infra.s3blob.application.contract.BlobGottenResult;
import com.infra.s3blob.application.contract.CopyBlobCommand;
import com.infra.s3blob.application.contract.DeleteBatchBlobsCommand;
import com.infra.s3blob.application.contract.DeleteBlobCommand;
import com.infra.s3blob.application.contract.GeneratePresignedDownloadCommand;
import com.infra.s3blob.application.contract.GeneratePresignedUploadCommand;
import com.infra.s3blob.application.contract.PresignedUrlGottenResult;
import com.infra.s3blob.application.contract.UploadStreamBlobCommand;
import com.infra.s3blob.application.contract.UploadTextBlobCommand;
import com.infra.s3blob.application.port.out.S3BlobSampleGatewayPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link S3BlobSampleCommandService} 單元測試 (CQRS Command Side)
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("S3BlobSampleCommandService UseCase 單元測試 (CQRS Command Side)")
class S3BlobSampleCommandServiceTest {

    @Mock
    private S3BlobSampleGatewayPort gatewayPort;

    private S3BlobSampleCommandService commandService;

    @BeforeEach
    void setUp() {
        commandService = new S3BlobSampleCommandService(gatewayPort);
    }

    /**
     * Feature: 純文字與串流檔案上傳用例 (UploadBlobUseCase)
     * Scenario: 依命名策略產生安全鍵名後分別透過位元組與串流上傳至 S3
     * Given gatewayPort 回傳安全鍵名與上傳後中繼資料
     * When 呼叫 uploadText() 與 uploadStream()
     * Then 皆應正確委派至 gatewayPort 並回傳對應 BlobGottenResult
     */
    @Test
    @DisplayName("Feature: UploadBlobUseCase - Scenario: 純文字與串流上傳皆自動產生安全鍵名並成功回傳")
    void shouldUploadTextAndStreamViaGatewayPort() {
        when(gatewayPort.generateSafeKey("notes", "a.txt")).thenReturn("notes/2026/12/27/u1.txt");
        BlobGottenResult expectedText = new BlobGottenResult(
                "demo-bucket", "demo-service/notes/2026/12/27/u1.txt", 5L,
                "text/plain; charset=utf-8", "e1", Instant.now(), Map.of("k", "v"));
        when(gatewayPort.uploadBytes(eq("notes/2026/12/27/u1.txt"), any(byte[].class),
                eq("text/plain; charset=utf-8"), eq(Map.of("k", "v"))))
                .thenReturn(expectedText);

        BlobGottenResult textRes = commandService.uploadText(
                new UploadTextBlobCommand("notes", "a.txt", "hello", null, Map.of("k", "v")));
        assertThat(textRes.objectKey()).isEqualTo("demo-service/notes/2026/12/27/u1.txt");

        when(gatewayPort.generateSafeKey("uploads", "big.bin")).thenReturn("uploads/2026/12/27/u2.bin");
        BlobGottenResult expectedStream = new BlobGottenResult(
                "demo-bucket", "demo-service/uploads/2026/12/27/u2.bin", 3L,
                "application/octet-stream", "e2", Instant.now(), Map.of());
        ByteArrayInputStream bin = new ByteArrayInputStream("abc".getBytes(StandardCharsets.UTF_8));
        when(gatewayPort.uploadStream("uploads/2026/12/27/u2.bin", bin, 3L, "application/octet-stream", Map.of()))
                .thenReturn(expectedStream);

        BlobGottenResult streamRes = commandService.uploadStream(
                new UploadStreamBlobCommand("", "big.bin", "application/octet-stream", 3L, bin, Map.of()));
        assertThat(streamRes.eTag()).isEqualTo("e2");
    }

    /**
     * Feature: 複製與刪除用例 (CopyBlobUseCase / DeleteBlobUseCase)
     * Scenario: 執行伺服器端複製、單筆刪除與批次刪除
     * Given gatewayPort 支援 copy、delete 與 deleteBatch
     * When 依序呼叫 copy()、delete() 與 deleteBatch()
     * Then 應回傳複製後中繼資料、呼叫單筆刪除並回傳批次刪除統計
     */
    @Test
    @DisplayName("Feature: CopyBlobUseCase & DeleteBlobUseCase - Scenario: 伺服器端複製、單筆與批次刪除")
    void shouldCopyAndDeleteObjects() {
        BlobGottenResult copied = new BlobGottenResult(
                "demo-bucket", "demo-service/archive/b.txt", 10L, "text/plain", "ec", Instant.now(), Map.of());
        when(gatewayPort.copy("notes/a.txt", "archive/b.txt")).thenReturn(copied);
        when(gatewayPort.deleteBatch(List.of("k1", "k2"))).thenReturn(2L);

        assertThat(commandService.copy(new CopyBlobCommand("notes/a.txt", "archive/b.txt")).objectKey())
                .isEqualTo("demo-service/archive/b.txt");

        commandService.delete(new DeleteBlobCommand("notes/a.txt"));
        verify(gatewayPort).delete("notes/a.txt");

        BlobBatchDeletedResult batchResult = commandService.deleteBatch(new DeleteBatchBlobsCommand(List.of("k1", "k2")));
        assertThat(batchResult.requestedCount()).isEqualTo(2);
        assertThat(batchResult.deletedCount()).isEqualTo(2L);
    }

    /**
     * Feature: 預簽名網址簽發用例 (GeneratePresignedUrlUseCase)
     * Scenario: 簽發下載與直傳預簽名 URL 並正確轉換秒數為 Duration
     * Given gatewayPort 支援 presignDownload 與 presignUpload
     * When 呼叫 presignDownload(expirySeconds=600) 與 presignUpload(expirySeconds=300)
     * Then 應傳遞對應 Duration 並回傳預簽名契約結果
     */
    @Test
    @DisplayName("Feature: GeneratePresignedUrlUseCase - Scenario: 簽發預簽名下載與直傳 PUT 網址")
    void shouldGeneratePresignedDownloadAndUploadUrls() {
        PresignedUrlGottenResult dl = new PresignedUrlGottenResult(
                "http://localhost:9000/demo-bucket/k?sig=1", "GET", "demo-bucket", "k", Instant.now(), Map.of());
        when(gatewayPort.presignDownload("k", Duration.ofSeconds(600), "報表.pdf")).thenReturn(dl);

        PresignedUrlGottenResult dlRes = commandService.presignDownload(
                new GeneratePresignedDownloadCommand("k", 600L, "報表.pdf"));
        assertThat(dlRes.httpMethod()).isEqualTo("GET");

        when(gatewayPort.generateSafeKey("direct-uploads", "pic.png")).thenReturn("direct-uploads/2026/12/27/p.png");
        PresignedUrlGottenResult up = new PresignedUrlGottenResult(
                "http://localhost:9000/demo-bucket/p?sig=2", "PUT", "demo-bucket", "p",
                Instant.now(), Map.of("Content-Type", "image/png"));
        when(gatewayPort.presignUpload("direct-uploads/2026/12/27/p.png", "image/png", Duration.ofSeconds(300)))
                .thenReturn(up);

        PresignedUrlGottenResult upRes = commandService.presignUpload(
                new GeneratePresignedUploadCommand(null, "pic.png", "image/png", 300L));
        assertThat(upRes.httpMethod()).isEqualTo("PUT");
        assertThat(upRes.requiredHeaders()).containsEntry("Content-Type", "image/png");
    }
}
