package com.infra.demo.presentation.consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

/**
 * RabbitMQ 延遲佇列測試消費端單元測試
 * <p>
 * <b>【測試規範遵循】</b><br>
 * 遵循 AGENTS.md 規範：使用 Gherkin 語法撰寫業務情境描述。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RabbitDelayTestConsumer 單元測試")
class RabbitDelayTestConsumerTest {

    private RabbitDelayTestConsumer consumer;

    @BeforeEach
    void setUp() {
        consumer = new RabbitDelayTestConsumer();
    }

    /**
     * Feature: 延遲訊息消費
     * Scenario: 成功接收到期訊息並輸出日誌
     * Given 收到來自 RabbitMQ 延遲到期之訊息載荷與 traceId
     * When 消費端觸發 onDelayMessageReceived()
     * Then 應正常完成日誌記錄且不拋出任何異常
     */
    @Test
    @DisplayName("Feature: 延遲訊息消費 - Scenario: 成功接收到期訊息並輸出日誌")
    void testOnDelayMessageReceived() {
        Map<String, Object> payload = Map.of(
                "bizId", "ORDER-999",
                "content", "訂單逾期測試",
                "delaySeconds", 10L
        );
        assertDoesNotThrow(() -> consumer.onDelayMessageReceived(payload, "trace-abc-123"));
    }
}
