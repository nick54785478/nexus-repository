package com.infra.demo.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.CommonErrorHandler;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Kafka 消費端配置單元測試
 * <p>
 * <b>【測試規範遵循】</b><br>
 * 遵循 AGENTS.md 規範：使用 Gherkin 語法撰寫業務情境描述。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("KafkaConsumerConfig 單元測試")
class KafkaConsumerConfigTest {

    @Mock
    private KafkaOperations<Object, Object> kafkaOperations;

    /**
     * Feature: Kafka 消費端異常處理器裝配
     * Scenario: 成功建立包含重試與 DLQ 發布能力的 CommonErrorHandler
     * Given 具備 KafkaOperations 實例
     * When 呼叫 kafkaErrorHandler()
     * Then 應成功產生非 null 之 CommonErrorHandler Bean
     */
    @Test
    @DisplayName("Feature: Kafka 異常處理器 - Scenario: 成功建立 CommonErrorHandler 實例")
    void testKafkaErrorHandlerCreation() {
        // Given
        KafkaConsumerConfig config = new KafkaConsumerConfig();

        // When
        CommonErrorHandler errorHandler = config.kafkaErrorHandler(kafkaOperations);

        // Then
        assertThat(errorHandler).isNotNull();
    }
}
