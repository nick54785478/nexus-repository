package com.blcpgt.sdk.s3blob.config;

import com.blcpgt.sdk.s3blob.application.contract.PresignedBlobUrl;
import com.blcpgt.sdk.s3blob.application.port.BlobKeyNamingStrategy;
import com.blcpgt.sdk.s3blob.application.port.BlobPresignOperator;
import com.blcpgt.sdk.s3blob.application.port.BlobStorageOperator;
import com.blcpgt.sdk.s3blob.infra.support.BlobKeySanitizer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link S3BlobSdkAutoConfiguration} 自動裝配測試
 *
 * @author blcpgt
 * @since 1.0.0
 */
@DisplayName("S3BlobSdkAutoConfiguration 自動裝配測試 (S3Client / 內外網分離 Presigner / 開關控制)")
class S3BlobSdkAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(S3BlobSdkAutoConfiguration.class));

    /**
     * Feature: S3 Blob SDK 全量自動裝配與內外網分離預簽名實測
     * Scenario: 配置內網 endpoint 與外網 public-endpoint 時自動裝配全部 Bean，且離線本地 SigV4 預簽名指向外網位址
     * Given spring.application.name=order-service、endpoint=http://minio:9000、public-endpoint=https://files.example.com
     * When 啟動容器並呼叫 BlobPresignOperator.presignDownload("invoices/a.pdf")
     * Then 應裝配全部核心 Bean，前綴為 order-service，且簽發 URL 主機為 https://files.example.com（Path-Style）
     */
    @Test
    @DisplayName("Feature: S3Blob 自動裝配 - Scenario: 預設全量裝配並驗證 public-endpoint 獨立生效於 SigV4 預簽名")
    void shouldAutoConfigureAllBeansAndApplyPublicEndpointToPresigner() {
        contextRunner
                .withPropertyValues(
                        "spring.application.name=order-service",
                        "blcpgt.s3blob.default-bucket=demo-bucket",
                        "blcpgt.s3blob.endpoint=http://minio:9000",
                        "blcpgt.s3blob.public-endpoint=https://files.example.com",
                        "blcpgt.s3blob.region=us-east-1",
                        "blcpgt.s3blob.access-key=minioadmin",
                        "blcpgt.s3blob.secret-key=minioadmin",
                        "blcpgt.s3blob.path-style-access=true"
                )
                .run(context -> {
                    assertThat(context).hasSingleBean(S3Client.class);
                    assertThat(context).hasSingleBean(S3Presigner.class);
                    assertThat(context).hasSingleBean(BlobStorageOperator.class);
                    assertThat(context).hasSingleBean(BlobPresignOperator.class);
                    assertThat(context).hasSingleBean(BlobKeyNamingStrategy.class);
                    assertThat(context.getBean(BlobKeySanitizer.class).getNormalizedPrefix())
                            .isEqualTo("order-service");

                    // 離線本地計算 SigV4 簽章驗證內外網分離與 Path-Style 生效
                    PresignedBlobUrl presigned = context.getBean(BlobPresignOperator.class)
                            .presignDownload("invoices/a.pdf");
                    assertThat(presigned.url())
                            .startsWith("https://files.example.com/demo-bucket/order-service/invoices/a.pdf")
                            .contains("X-Amz-Signature=");
                });
    }

    /**
     * Feature: 預簽名子開關獨立停用與顯式關閉命名空間前綴
     * Scenario: 設定 presign.enabled=false 且 key-prefix="" 時不裝配 S3Presigner 與 BlobPresignOperator
     * Given blcpgt.s3blob.presign.enabled=false 與 blcpgt.s3blob.key-prefix=""
     * When 啟動容器
     * Then 應僅裝配 BlobStorageOperator，不裝配 BlobPresignOperator，且前綴為空字串
     */
    @Test
    @DisplayName("Feature: S3Blob 自動裝配 - Scenario: 支援停用預簽名子開關與顯式關閉前綴隔離")
    void shouldRespectPresignToggleAndEmptyKeyPrefix() {
        contextRunner
                .withPropertyValues(
                        "spring.application.name=worker-service",
                        "blcpgt.s3blob.key-prefix=",
                        "blcpgt.s3blob.endpoint=http://localhost:9000",
                        "blcpgt.s3blob.access-key=test",
                        "blcpgt.s3blob.secret-key=test",
                        "blcpgt.s3blob.presign.enabled=false"
                )
                .run(context -> {
                    assertThat(context).hasSingleBean(BlobStorageOperator.class);
                    assertThat(context).doesNotHaveBean(S3Presigner.class);
                    assertThat(context).doesNotHaveBean(BlobPresignOperator.class);
                    assertThat(context.getBean(BlobKeySanitizer.class).getNormalizedPrefix()).isEmpty();
                });
    }

    /**
     * Feature: 總開關關閉時零裝配
     * Scenario: 設定 blcpgt.s3blob.enabled=false 時容器內不註冊任何 S3Blob SDK Bean
     * Given blcpgt.s3blob.enabled=false
     * When 啟動容器
     * Then 所有 S3Blob SDK Bean 皆不應存在
     */
    @Test
    @DisplayName("Feature: S3Blob 自動裝配 - Scenario: 總開關關閉時不裝配任何 Bean")
    void shouldNotAutoConfigureWhenDisabled() {
        contextRunner
                .withPropertyValues("blcpgt.s3blob.enabled=false")
                .run(context -> {
                    assertThat(context).doesNotHaveBean(BlobKeySanitizer.class);
                    assertThat(context).doesNotHaveBean(S3Client.class);
                    assertThat(context).doesNotHaveBean(BlobStorageOperator.class);
                    assertThat(context).doesNotHaveBean(BlobPresignOperator.class);
                });
    }
}
