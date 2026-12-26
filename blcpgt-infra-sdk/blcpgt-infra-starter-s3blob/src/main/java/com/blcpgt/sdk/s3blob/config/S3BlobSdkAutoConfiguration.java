package com.blcpgt.sdk.s3blob.config;

import com.blcpgt.sdk.s3blob.application.port.BlobKeyNamingStrategy;
import com.blcpgt.sdk.s3blob.application.port.BlobPresignOperator;
import com.blcpgt.sdk.s3blob.application.port.BlobStorageOperator;
import com.blcpgt.sdk.s3blob.infra.adapter.S3BlobPresignOperatorImpl;
import com.blcpgt.sdk.s3blob.infra.adapter.S3BlobStorageOperatorImpl;
import com.blcpgt.sdk.s3blob.infra.support.BlobKeySanitizer;
import com.blcpgt.sdk.s3blob.infra.support.DateUuidBlobKeyNamingStrategy;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.http.SdkHttpClient;
import software.amazon.awssdk.http.apache5.Apache5HttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.net.URI;

/**
 * S3 協議物件儲存 SDK 自動裝配入口類別 (AWS SDK v2 跨中間件相容引擎)
 * <p>
 * <b>【自動裝配能力】</b>
 * <ul>
 *   <li>{@link BlobKeySanitizer}：全域路徑防穿越與多服務 {@code key-prefix} 隔離。</li>
 *   <li>{@link BlobKeyNamingStrategy}：預設日期分層 + UUID 命名策略（SPI 可覆蓋）。</li>
 *   <li>{@link S3Client}：整合 Apache HttpClient 5 連線池、Path-Style 與 {@code WHEN_REQUIRED} 相容性 Checksum。</li>
 *   <li>{@link S3Presigner}：支援獨立 {@code public-endpoint} 解決 Docker／K8s 內外網分離 SigV4 簽章。</li>
 *   <li>{@link BlobStorageOperator} 與 {@link BlobPresignOperator}：對外純 Java 業務操作埠。</li>
 * </ul>
 * 所有 Bean 皆標註 {@link ConditionalOnMissingBean} 且 {@link S3Client}／{@link S3Presigner} 皆配置 {@code destroyMethod = "close"}。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
@AutoConfiguration
@ConditionalOnClass(S3Client.class)
@ConditionalOnProperty(prefix = "blcpgt.s3blob", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(S3BlobSdkProperties.class)
public class S3BlobSdkAutoConfiguration {

    /**
     * 註冊全域物件鍵路徑淨化與命名空間前綴解析器
     *
     * @param properties  S3 Blob SDK 配置屬性
     * @param environment Spring 環境物件
     * @return {@link BlobKeySanitizer}
     */
    @Bean
    @ConditionalOnMissingBean(BlobKeySanitizer.class)
    public BlobKeySanitizer blobKeySanitizer(S3BlobSdkProperties properties, Environment environment) {
        String configuredPrefix = properties.getKeyPrefix();
        String effectivePrefix;
        if (configuredPrefix != null) {
            effectivePrefix = configuredPrefix;
        } else if (properties.isUseApplicationNameAsPrefix()) {
            effectivePrefix = environment.getProperty("spring.application.name", "");
        } else {
            effectivePrefix = "";
        }
        return new BlobKeySanitizer(effectivePrefix);
    }

    /**
     * 註冊預設日期分層 + UUID 物件鍵命名策略 SPI
     *
     * @param keySanitizer 物件鍵淨化器
     * @return {@link DateUuidBlobKeyNamingStrategy}
     */
    @Bean
    @ConditionalOnMissingBean(BlobKeyNamingStrategy.class)
    public BlobKeyNamingStrategy blobKeyNamingStrategy(BlobKeySanitizer keySanitizer) {
        return new DateUuidBlobKeyNamingStrategy(keySanitizer);
    }

    /**
     * 註冊 AWS SDK v2 同步 {@link S3Client}（含連線池逾時設定與優雅釋放）
     *
     * @param properties S3 Blob SDK 配置屬性
     * @return {@link S3Client}
     */
    @Bean(destroyMethod = "close")
    @ConditionalOnMissingBean(S3Client.class)
    public S3Client s3Client(S3BlobSdkProperties properties) {
        SdkHttpClient httpClient = Apache5HttpClient.builder()
                .connectionTimeout(properties.getConnectTimeout())
                .socketTimeout(properties.getReadTimeout())
                .maxConnections(Math.max(properties.getMaxConnections(), 1))
                .build();

        S3Configuration serviceConfig = buildS3Configuration(properties);
        S3ClientBuilder builder = S3Client.builder()
                .httpClient(httpClient)
                .region(resolveRegion(properties))
                .credentialsProvider(resolveCredentialsProvider(properties))
                .serviceConfiguration(serviceConfig);

        if (properties.isChecksumWhenRequired()) {
            builder.requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                    .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED);
        }
        if (hasText(properties.getEndpoint())) {
            builder.endpointOverride(URI.create(properties.getEndpoint().trim()));
        }
        return builder.build();
    }

    /**
     * 註冊獨立 {@link S3Presigner}（優先採用 {@code public-endpoint} 以支援內外網分離之 SigV4 簽章）
     *
     * @param properties S3 Blob SDK 配置屬性
     * @return {@link S3Presigner}
     */
    @Bean(destroyMethod = "close")
    @ConditionalOnMissingBean(S3Presigner.class)
    @ConditionalOnProperty(prefix = "blcpgt.s3blob.presign", name = "enabled", havingValue = "true", matchIfMissing = true)
    public S3Presigner s3Presigner(S3BlobSdkProperties properties) {
        S3Presigner.Builder builder = S3Presigner.builder()
                .region(resolveRegion(properties))
                .credentialsProvider(resolveCredentialsProvider(properties))
                .serviceConfiguration(buildS3Configuration(properties));

        String presignEndpoint = hasText(properties.getPublicEndpoint())
                ? properties.getPublicEndpoint().trim()
                : (hasText(properties.getEndpoint()) ? properties.getEndpoint().trim() : null);
        if (presignEndpoint != null) {
            builder.endpointOverride(URI.create(presignEndpoint));
        }
        return builder.build();
    }

    /**
     * 註冊預設的 S3 協議物件儲存操作埠 ({@link BlobStorageOperator})
     *
     * @param s3Client     同步 S3 用戶端
     * @param keySanitizer 物件鍵淨化器
     * @param properties   S3 Blob SDK 配置屬性
     * @return {@link S3BlobStorageOperatorImpl}
     */
    @Bean
    @ConditionalOnBean(S3Client.class)
    @ConditionalOnMissingBean(BlobStorageOperator.class)
    public BlobStorageOperator blobStorageOperator(
            S3Client s3Client,
            BlobKeySanitizer keySanitizer,
            S3BlobSdkProperties properties) {
        return new S3BlobStorageOperatorImpl(s3Client, keySanitizer, properties);
    }

    /**
     * 註冊預設的 S3 協議預簽名網址簽發埠 ({@link BlobPresignOperator})
     *
     * @param s3Presigner  獨立 S3 預簽名器
     * @param keySanitizer 物件鍵淨化器
     * @param properties   S3 Blob SDK 配置屬性
     * @return {@link S3BlobPresignOperatorImpl}
     */
    @Bean
    @ConditionalOnBean(S3Presigner.class)
    @ConditionalOnMissingBean(BlobPresignOperator.class)
    @ConditionalOnProperty(prefix = "blcpgt.s3blob.presign", name = "enabled", havingValue = "true", matchIfMissing = true)
    public BlobPresignOperator blobPresignOperator(
            S3Presigner s3Presigner,
            BlobKeySanitizer keySanitizer,
            S3BlobSdkProperties properties) {
        return new S3BlobPresignOperatorImpl(s3Presigner, keySanitizer, properties);
    }

    /**
     * 建構統一 S3 協議服務行為配置（Path-Style 與 Chunked Encoding 開關）
     *
     * @param properties S3 Blob SDK 配置屬性
     * @return {@link S3Configuration}
     */
    private S3Configuration buildS3Configuration(S3BlobSdkProperties properties) {
        return S3Configuration.builder()
                .pathStyleAccessEnabled(properties.isPathStyleAccess())
                .chunkedEncodingEnabled(properties.isChunkedEncodingEnabled())
                .build();
    }

    /**
     * 解析有效 AWS / S3 區域物件（未填寫時預設 {@code us-east-1}）
     *
     * @param properties S3 Blob SDK 配置屬性
     * @return {@link Region}
     */
    private Region resolveRegion(S3BlobSdkProperties properties) {
        String regionValue = hasText(properties.getRegion()) ? properties.getRegion().trim() : "us-east-1";
        return Region.of(regionValue);
    }

    /**
     * 依配置決定憑證提供者：填寫靜態金鑰時走 {@link StaticCredentialsProvider}，留空時自動退回 AWS IAM 預設鏈
     *
     * @param properties S3 Blob SDK 配置屬性
     * @return {@link AwsCredentialsProvider}
     */
    private AwsCredentialsProvider resolveCredentialsProvider(S3BlobSdkProperties properties) {
        if (hasText(properties.getAccessKey()) && hasText(properties.getSecretKey())) {
            return StaticCredentialsProvider.create(
                    AwsBasicCredentials.create(properties.getAccessKey().trim(), properties.getSecretKey().trim()));
        }
        return DefaultCredentialsProvider.builder().build();
    }

    /**
     * 判斷字串是否非空且含非空白字元
     *
     * @param value 待檢字串
     * @return 是否有實質文字內容
     */
    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
