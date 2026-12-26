package com.infra.demo.presentation.consumer;

import com.blcpgt.sdk.core.constant.TraceConstants;
import com.blcpgt.sdk.redis.application.exception.LockAcquisitionException;
import com.blcpgt.sdk.redis.application.port.DistributedLockOperator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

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

    @Mock
    private DistributedLockOperator distributedLockOperator;

    private RabbitDelayTestConsumer consumer;

    @BeforeEach
    void setUp() {
        consumer = new RabbitDelayTestConsumer(distributedLockOperator);
    }

    /**
     * Feature: 延遲訊息消費與分散式鎖保護
     * Scenario: 成功取得 Redis 分散式鎖接收到期訊息並清理 MDC
     * Given 收到來自 RabbitMQ 延遲到期之訊息載荷 (bizId="ORDER-999") 與 traceId
     *   And DistributedLockOperator 正常取得鎖 "rabbit:delay-test:ORDER-999"
     * When 消費端觸發 onDelayMessageReceived()
     * Then 應透過 DistributedLockOperator 執行鎖內消費邏輯、不拋出異常，且結束後清理 MDC
     */
    @Test
    @DisplayName("Feature: 延遲訊息消費 - Scenario: 成功取得分散式鎖處理到期訊息並清理 MDC")
    void testOnDelayMessageReceived() {
        doAnswer(invocation -> {
            Runnable action = invocation.getArgument(2);
            action.run();
            return null;
        }).when(distributedLockOperator).executeWithLock(anyString(), any(Duration.class), any(Runnable.class));

        Map<String, Object> payload = Map.of(
                "bizId", "ORDER-999",
                "content", "訂單逾期測試",
                "delaySeconds", 10L
        );

        assertDoesNotThrow(() -> consumer.onDelayMessageReceived(payload, "trace-abc-123"));
        verify(distributedLockOperator).executeWithLock(
                eq("rabbit:delay-test:ORDER-999"),
                eq(Duration.ofSeconds(3)),
                any(Runnable.class)
        );
        assertThat(MDC.get(TraceConstants.MDC_TRACE_ID_KEY)).isNull();
    }

    /**
     * Feature: 延遲訊息消費防併發重入
     * Scenario: 搶鎖逾時應拋出 LockAcquisitionException 並保證清理 MDC
     * Given DistributedLockOperator 針對鎖鍵 "rabbit:delay-test:ORDER-999" 拋出 LockAcquisitionException
     * When 消費端觸發 onDelayMessageReceived()
     * Then 應拋出 LockAcquisitionException 且 MDC 不殘留 traceId
     */
    @Test
    @DisplayName("Feature: 延遲訊息消費 - Scenario: 搶鎖逾時拋出 LockAcquisitionException 並清理 MDC")
    void testOnDelayMessageReceivedLockTimeout() {
        doThrow(new LockAcquisitionException("rabbit:delay-test:ORDER-999", "取得分散式鎖逾時"))
                .when(distributedLockOperator).executeWithLock(eq("rabbit:delay-test:ORDER-999"), eq(Duration.ofSeconds(3)), any(Runnable.class));

        Map<String, Object> payload = Map.of(
                "bizId", "ORDER-999",
                "content", "訂單逾期測試",
                "delaySeconds", 10L
        );

        assertThatThrownBy(() -> consumer.onDelayMessageReceived(payload, "trace-abc-lock"))
                .isInstanceOf(LockAcquisitionException.class);
        assertThat(MDC.get(TraceConstants.MDC_TRACE_ID_KEY)).isNull();
    }
}
