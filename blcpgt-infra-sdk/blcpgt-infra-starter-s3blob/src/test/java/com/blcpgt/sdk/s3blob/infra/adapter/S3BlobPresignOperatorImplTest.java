package com.blcpgt.sdk.s3blob.infra.adapter;

import com.blcpgt.sdk.s3blob.application.contract.PresignedBlobUrl;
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
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link S3BlobPresignOperatorImpl} 單元測試
 *
 * @author blcpgt
 * @since 1.0.0
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("S3BlobPresignOperatorImpl (下載含中文檔名 / 直傳 Content-Type / 期限護欄) 單元測試")
class S3BlobPresignOperatorImplTest {

    @Mock
    private S3Presigner s3Presigner;

    private S3BlobPresignOperatorImpl presignOperator;

    @BeforeEach
    void setUp() {
        S3BlobSdkProperties properties = new S3BlobSdkProperties();
        properties.setDefaultBucket("demo-bucket");
        properties.getPresign().setDefaultExpiry(Duration.ofMinutes(15));
        properties.getPresign().setMaxExpiry(Duration.ofDays(7));

        presignOperator = new S3BlobPresignOperatorImpl(
                s3Presigner,
                new BlobKeySanitizer("demo-service"),
                properties
        );
    }

    /**
     * Feature: 簽發帶瀏覽器另存檔名之預簽名下載網址
     * Scenario: 傳入中文下載檔名時自動注入 RFC 5987 Content-Disposition 並回傳 GET 契約
     * Given S3Presigner 回傳有效下載 URL
     * When 呼叫 presignDownload(null, "reports/2026.pdf", Duration.ofMinutes(10), "年度報表.pdf")
     * Then 請求應攜帶 UTF-8 編碼之 Content-Disposition 且回傳 httpMethod="GET"
     */
    @Test
    @DisplayName("Feature: 預簽名網址 - Scenario: 下載預簽名自動注入 RFC 5987 UTF-8 Content-Disposition")
    void shouldPresignDownloadWithAttachmentDisposition() throws Exception {
        PresignedGetObjectRequest mockResp = mock(PresignedGetObjectRequest.class);
        when(mockResp.url()).thenReturn(URI.create("https://files.example.com/demo-bucket/demo-service/reports/2026.pdf?X-Amz-Signature=abc").toURL());
        when(mockResp.expiration()).thenReturn(Instant.parse("2026-12-27T03:00:00Z"));
        when(s3Presigner.presignGetObject(any(GetObjectPresignRequest.class))).thenReturn(mockResp);

        PresignedBlobUrl result = presignOperator.presignDownload(
                null, "reports/2026.pdf", Duration.ofMinutes(10), "年度報表.pdf");

        ArgumentCaptor<GetObjectPresignRequest> captor = ArgumentCaptor.forClass(GetObjectPresignRequest.class);
        verify(s3Presigner).presignGetObject(captor.capture());
        assertThat(captor.getValue().getObjectRequest().responseContentDisposition())
                .startsWith("attachment; filename=")
                .contains("filename*=UTF-8''");
        assertThat(result.httpMethod()).isEqualTo("GET");
        assertThat(result.objectKey()).isEqualTo("demo-service/reports/2026.pdf");
    }

    /**
     * Feature: 簽發前端直傳 PUT 預簽名網址並綁定 Content-Type
     * Scenario: 指定 contentType="image/png" 時寫入 PutObjectRequest 並回傳於 requiredHeaders
     * Given S3Presigner 回傳有效直傳 URL
     * When 呼叫 presignUpload("avatars/u1.png", "image/png")
     * Then 回傳 httpMethod="PUT" 且 requiredHeaders 應包含 Content-Type=image/png
     */
    @Test
    @DisplayName("Feature: 預簽名網址 - Scenario: 直傳 PUT 預簽名綁定 Content-Type 並回傳 requiredHeaders")
    void shouldPresignUploadWithRequiredContentTypeHeader() throws Exception {
        PresignedPutObjectRequest mockResp = mock(PresignedPutObjectRequest.class);
        when(mockResp.url()).thenReturn(URI.create("https://files.example.com/demo-bucket/demo-service/avatars/u1.png?X-Amz-Signature=xyz").toURL());
        when(mockResp.expiration()).thenReturn(Instant.parse("2026-12-27T03:00:00Z"));
        when(s3Presigner.presignPutObject(any(PutObjectPresignRequest.class))).thenReturn(mockResp);

        PresignedBlobUrl result = presignOperator.presignUpload("avatars/u1.png", "image/png");

        ArgumentCaptor<PutObjectPresignRequest> captor = ArgumentCaptor.forClass(PutObjectPresignRequest.class);
        verify(s3Presigner).presignPutObject(captor.capture());
        assertThat(captor.getValue().putObjectRequest().contentType()).isEqualTo("image/png");
        assertThat(result.httpMethod()).isEqualTo("PUT");
        assertThat(result.requiredHeaders()).containsEntry("Content-Type", "image/png");
    }

    /**
     * Feature: 預簽名有效期限護欄校驗
     * Scenario: 傳入小於等於 0 或超過 7 天上限之 expiry 時立即拒絕
     * Given maxExpiry=7d
     * When 呼叫 presignDownload 並傳入 Duration.ZERO 或 Duration.ofDays(8)
     * Then 皆應拋出 BlobValidationException (400)
     */
    @Test
    @DisplayName("Feature: 預簽名網址 - Scenario: 阻擋非正數或超過 7 天上限之預簽名期限")
    void shouldRejectInvalidPresignExpiry() {
        assertThatThrownBy(() -> presignOperator.presignDownload(null, "a.txt", Duration.ZERO, null))
                .isInstanceOf(BlobValidationException.class);
        assertThatThrownBy(() -> presignOperator.presignDownload(null, "a.txt", Duration.ofDays(8), null))
                .isInstanceOf(BlobValidationException.class);

        when(s3Presigner.presignGetObject(any(GetObjectPresignRequest.class)))
                .thenThrow(SdkClientException.create("signing failed"));
        assertThatThrownBy(() -> presignOperator.presignDownload("a.txt"))
                .isInstanceOf(BlobStorageException.class);

        when(s3Presigner.presignPutObject(any(PutObjectPresignRequest.class)))
                .thenThrow(SdkClientException.create("signing failed"));
        assertThatThrownBy(() -> presignOperator.presignUpload("a.txt", null))
                .isInstanceOf(BlobStorageException.class);
    }
}
