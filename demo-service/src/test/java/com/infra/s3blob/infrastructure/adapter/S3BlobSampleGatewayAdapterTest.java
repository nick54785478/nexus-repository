package com.infra.s3blob.infrastructure.adapter;

import com.blcpgt.sdk.s3blob.application.contract.BlobObjectMetadata;
import com.blcpgt.sdk.s3blob.application.contract.UploadBlobCommand;
import com.blcpgt.sdk.s3blob.application.port.BlobKeyNamingStrategy;
import com.blcpgt.sdk.s3blob.application.port.BlobPresignOperator;
import com.blcpgt.sdk.s3blob.application.port.BlobStorageOperator;
import com.blcpgt.sdk.s3blob.config.S3BlobSdkProperties;
import com.blcpgt.sdk.s3blob.infra.support.BlobKeySanitizer;
import com.infra.s3blob.application.contract.BlobGottenResult;
import com.infra.s3blob.application.contract.S3BlobSdkStatusGottenResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * {@link S3BlobSampleGatewayAdapter} 單元測試 (Outbound Adapter)
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("S3BlobSampleGatewayAdapter Outbound Adapter 單元測試")
class S3BlobSampleGatewayAdapterTest {

    @Mock
    private BlobStorageOperator blobStorageOperator;

    @Mock
    private BlobPresignOperator blobPresignOperator;

    @Mock
    private BlobKeyNamingStrategy blobKeyNamingStrategy;

    /**
     * Feature: S3Blob 基礎設施出站適配器橋接與狀態彙整
     * Scenario: 委派上傳至 SDK BlobStorageOperator 並彙整 SDK 狀態資訊
     * Given 已裝配 S3BlobSdkProperties 與 Mock SDK Port
     * When 呼叫 uploadBytes() 與 getSdkStatus()
     * Then 應正確轉換契約並回傳正規化前綴與端點資訊
     */
    @Test
    @DisplayName("Feature: S3BlobSampleGatewayAdapter - Scenario: 正確委派 SDK 上傳並回傳完整狀態資訊")
    void shouldBridgeUploadAndReturnSdkStatus() {
        S3BlobSdkProperties props = new S3BlobSdkProperties();
        props.setDefaultBucket("demo-bucket");
        props.setEndpoint("http://localhost:9000");
        props.setPublicEndpoint("http://localhost:9000");

        S3BlobSampleGatewayAdapter adapter = new S3BlobSampleGatewayAdapter(
                blobStorageOperator, blobPresignOperator, blobKeyNamingStrategy,
                new BlobKeySanitizer("demo-service"), props);

        when(blobStorageOperator.upload(any(UploadBlobCommand.class)))
                .thenReturn(new BlobObjectMetadata("demo-bucket", "demo-service/a.txt", 4L,
                        "text/plain", "etag-1", Instant.now(), Map.of()));

        BlobGottenResult uploaded = adapter.uploadBytes("a.txt", "test".getBytes(StandardCharsets.UTF_8), "text/plain", Map.of());
        S3BlobSdkStatusGottenResult status = adapter.getSdkStatus();

        assertThat(uploaded.eTag()).isEqualTo("etag-1");
        assertThat(status.enabled()).isTrue();
        assertThat(status.defaultBucket()).isEqualTo("demo-bucket");
        assertThat(status.keyPrefix()).isEqualTo("demo-service");
        assertThat(status.endpoint()).isEqualTo("http://localhost:9000");
    }
}
