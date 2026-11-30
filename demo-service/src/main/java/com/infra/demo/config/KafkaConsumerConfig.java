package com.infra.demo.config;

import org.apache.kafka.common.TopicPartition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

/**
 * Kafka 消費端容錯與死信佇列配置 (Kafka Consumer DLQ & Retry Configuration)
 * <p>
 * <b>【架構定位】</b><br>
 * 遵循 AGENTS.md 規範：全域配置類一律統一放置於專案根目錄下的 {@code config/} 套件中。<br>
 * 本配置提供：
 * <ol>
 *   <li><b>重試機制 (Retry Mechanism)</b>：使用 {@link FixedBackOff}，失敗時每隔 1000ms 重試，最多重試 3 次。</li>
 *   <li><b>死信轉發 (Dead Letter Queue / DLT)</b>：重試耗盡後由 {@link DeadLetterPublishingRecoverer} 自動轉發至 {@code {topic}.DLT}。</li>
 *   <li><b>動態分區適配</b>：指定分區為 {@code -1}，由 Kafka 生產端依預設策略分派，避免單分區死信主題拋出異常。</li>
 * </ol>
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Configuration
public class KafkaConsumerConfig {

    private static final Logger log = LoggerFactory.getLogger(KafkaConsumerConfig.class);

    /**
     * 註冊 Kafka 消費端通用異常處理器 (包含重試機制與 DLQ 死信轉發)
     *
     * @param kafkaOperations Kafka 操作模板，用於轉發死信訊息
     * @return CommonErrorHandler 實例
     */
    @Bean
    public CommonErrorHandler kafkaErrorHandler(KafkaOperations<Object, Object> kafkaOperations) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(
                kafkaOperations,
                (record, exception) -> {
                    log.error("[Kafka-DLQ-Publisher] 🚨 訊息重試耗盡，轉發至死信佇列: Topic=[{}.DLT], Key=[{}], 異常原因: {}",
                            record.topic(), record.key(), exception.getMessage());
                    return new TopicPartition(record.topic() + ".DLT", -1);
                }
        );

        // 重試策略：間隔 1000 毫秒，重試 3 次 (共嘗試 4 次: 1 次初試 + 3 次重試)
        FixedBackOff backOff = new FixedBackOff(1000L, 3L);
        DefaultErrorHandler errorHandler = new DefaultErrorHandler(recoverer, backOff);

        // 設置重試過程中的日誌級別為 WARN，避免刷滿 ERROR
        errorHandler.setLogLevel(org.springframework.kafka.KafkaException.Level.WARN);

        return errorHandler;
    }
}
