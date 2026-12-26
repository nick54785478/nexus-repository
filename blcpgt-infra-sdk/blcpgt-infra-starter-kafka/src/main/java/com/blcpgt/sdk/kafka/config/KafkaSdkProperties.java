package com.blcpgt.sdk.kafka.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Kafka SDK 外部化配置屬性 ({@code blcpgt.kafka.*})
 * <p>
 * 連線位址、序列化器與安全驗證等環境參數一律由下游微服務於 {@code spring.kafka.*} 自行配置，
 * 本屬性類僅控制 SDK 自身開關與橫切增強行為。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
@Data
@ConfigurationProperties(prefix = "blcpgt.kafka")
public class KafkaSdkProperties {

    /**
     * 是否啟用 Kafka SDK 自動裝配 (預設: true)
     */
    private boolean enabled = true;

    /**
     * 是否自動從 SLF4J MDC 提取 {@code traceId} 並寫入 Kafka Header ({@code X-Trace-Id}) (預設: true)
     */
    private boolean traceEnabled = true;

    /**
     * 預設重試次數參考設定 (預設: 3)
     */
    private int maxRetries = 3;
}
