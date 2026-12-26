package com.blcpgt.sdk.s3blob.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link S3BlobSdkProperties} 預設值檢核測試
 *
 * @author blcpgt
 * @since 1.0.0
 */
@DisplayName("S3BlobSdkProperties 預設配置安全性與相容性測試")
class S3BlobSdkPropertiesTest {

    /**
     * Feature: S3Blob SDK 安全與跨中間件相容預設值
     * Scenario: 驗證新建 S3BlobSdkProperties 具備跨第三方 S3 相容之保守預設參數
     * Given 預設建構之 S3BlobSdkProperties
     * When 檢查所有關鍵開關與閾值
     * Then 應啟用 checksumWhenRequired、關閉 chunkedEncodingEnabled、預設 10MB 分片閾值與 15m 預簽名
     */
    @Test
    @DisplayName("Feature: S3Blob 配置屬性 - Scenario: 預設啟用跨 S3 相容防護與安全資源上限")
    void shouldHaveSafeAndCrossVendorCompatibleDefaults() {
        S3BlobSdkProperties props = new S3BlobSdkProperties();

        assertThat(props.isEnabled()).isTrue();
        assertThat(props.isAutoCreateBucket()).isFalse();
        assertThat(props.getRegion()).isEqualTo("us-east-1");
        assertThat(props.isPathStyleAccess()).isTrue();
        assertThat(props.isChunkedEncodingEnabled()).isFalse();
        assertThat(props.isChecksumWhenRequired()).isTrue();
        assertThat(props.getMultipartThreshold()).isEqualTo(DataSize.ofMegabytes(10));
        assertThat(props.getMultipartPartSize()).isEqualTo(DataSize.ofMegabytes(5));
        assertThat(props.getMaxInMemoryBytes()).isEqualTo(DataSize.ofMegabytes(10));
        assertThat(props.getPresign().isEnabled()).isTrue();
        assertThat(props.getPresign().getDefaultExpiry()).isEqualTo(Duration.ofMinutes(15));
        assertThat(props.getPresign().getMaxExpiry()).isEqualTo(Duration.ofDays(7));
    }
}
