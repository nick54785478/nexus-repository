package com.infra.kafka.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Kafka Starter 配置屬性定義
 * 連線位址與安全驗證交由下游業務服務之 spring.kafka 定義
 */
@Data
@ConfigurationProperties(prefix = "infra.kafka")
public class InfraKafkaProperties {

    /**
     * 是否啟用 Infra Kafka 模組
     */
    private boolean enabled = true;

    /**
     * 是否開啟全鏈路 TraceId 自動寫入 Header
     */
    private boolean traceEnabled = true;

    /**
     * 預設重試次數
     */
    private int maxRetries = 3;
}
