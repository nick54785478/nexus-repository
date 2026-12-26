package com.infra.rabbitmq.presentation.consumer;

import com.blcpgt.sdk.core.constant.TraceConstants;
import com.blcpgt.sdk.rabbitmq.application.contract.DelayTaskEnvelope;
import com.blcpgt.sdk.redis.application.exception.LockAcquisitionException;
import com.blcpgt.sdk.redis.application.port.DistributedLockOperator;
import com.infra.rabbitmq.application.contract.DelaySampleTriggeredEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;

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
 * RabbitMQ Sample 消費端單元測試 (驗證繼承 SDK BaseEventListener 與 Redis 分散式鎖整合行為)
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RabbitMQ Sample 消費端單元測試 (BaseEventListener + DistributedLockOperator 驗證)")
class RabbitDelaySampleConsumerTest {

    private final ObjectMapper objectMapper = JsonMapper.builder().build();

    @Mock
    private DistributedLockOperator distributedLockOperator;

    /**
     * Feature: RabbitMQ Sample 透過 BaseEventListener 搭配分散式鎖消費純業務 BaseEvent
     * Scenario: 消費端收到 DelaySampleTriggeredEvent JSON 與 X-Trace-Id 後取得鎖完成處理並清理 MDC
     * Given 序列化 DelaySampleTriggeredEvent("ORD-SAMPLE-001", "延遲驗證訊息", 5L) 為 JSON
     *   And DistributedLockOperator 正常取得鎖 "rabbit:delay-sample:ORD-SAMPLE-001"
     * When 呼叫 RabbitDelaySampleConsumer.process(rawJson, "trace-rmq-sample-01")
     * Then 應以正確鎖鍵執行鎖內邏輯、正常消費不拋出異常，且結束後 MDC 不殘留 traceId
     */
    @Test
    @DisplayName("Feature: RabbitDelaySampleConsumer - Scenario: 成功取得分散式鎖消費 BaseEvent JSON 並清理 MDC")
    void shouldConsumeSampleDelayEventAndCleanMdc() {
        stubLockSuccess();
        RabbitDelaySampleConsumer consumer = new RabbitDelaySampleConsumer(objectMapper, distributedLockOperator);
        String rawJson = objectMapper.writeValueAsString(
                new DelaySampleTriggeredEvent("ORD-SAMPLE-001", "延遲驗證訊息", 5L, 1700000000000L)
        );

        assertDoesNotThrow(() -> consumer.process(rawJson, "trace-rmq-sample-01"));
        verify(distributedLockOperator).executeWithLock(
                eq("rabbit:delay-sample:ORD-SAMPLE-001"),
                eq(Duration.ofSeconds(3)),
                any(Runnable.class)
        );
        assertThat(MDC.get(TraceConstants.MDC_TRACE_ID_KEY)).isNull();
    }

    /**
     * Feature: RabbitMQ Sample 消費端分散式鎖逾時保護
     * Scenario: 當相同 BizId 正在處理導致搶鎖逾時時，拋出 LockAcquisitionException 且不洩漏 MDC
     * Given DistributedLockOperator 針對 "rabbit:delay-sample:ORD-SAMPLE-001" 拋出 LockAcquisitionException
     * When 呼叫 RabbitDelaySampleConsumer.process(rawJson, "trace-rmq-lock-fail")
     * Then 應拋出 LockAcquisitionException 且 MDC 不殘留 traceId
     */
    @Test
    @DisplayName("Feature: RabbitDelaySampleConsumer - Scenario: 搶鎖逾時拋出 LockAcquisitionException 並清理 MDC")
    void shouldPropagateLockExceptionOnSampleDelayEventTimeout() {
        doThrow(new LockAcquisitionException("rabbit:delay-sample:ORD-SAMPLE-001", "取得分散式鎖逾時"))
                .when(distributedLockOperator).executeWithLock(
                        eq("rabbit:delay-sample:ORD-SAMPLE-001"),
                        eq(Duration.ofSeconds(3)),
                        any(Runnable.class)
                );
        RabbitDelaySampleConsumer consumer = new RabbitDelaySampleConsumer(objectMapper, distributedLockOperator);
        String rawJson = objectMapper.writeValueAsString(
                new DelaySampleTriggeredEvent("ORD-SAMPLE-001", "延遲驗證訊息", 5L, 1700000000000L)
        );

        assertThatThrownBy(() -> consumer.process(rawJson, "trace-rmq-lock-fail"))
                .isInstanceOf(LockAcquisitionException.class);
        assertThat(MDC.get(TraceConstants.MDC_TRACE_ID_KEY)).isNull();
    }

    /**
     * Feature: RabbitMQ Sample 透過 BaseEventListener 搭配分散式鎖消費巢狀泛型 DelayTaskEnvelope
     * Scenario: 消費端收到 DelayTaskEnvelope<DelaySampleTriggeredEvent> JSON 後以 taskId 加鎖並清理 MDC
     * Given 序列化包含 DelaySampleTriggeredEvent 載荷與 traceId="trace-env-sample-02" 之 DelayTaskEnvelope
     *   And DistributedLockOperator 正常取得鎖 "rabbit:envelope-sample:<taskId>"
     * When 呼叫 RabbitEnvelopeSampleConsumer.process(rawJson)
     * Then 應依外殼 taskId 呼叫 DistributedLockOperator、正常消費不拋出異常，且結束後 MDC 不殘留 traceId
     */
    @Test
    @DisplayName("Feature: RabbitEnvelopeSampleConsumer - Scenario: 成功取得分散式鎖消費 DelayTaskEnvelope<E> 並清理 MDC")
    void shouldConsumeSampleDelayEnvelopeAndCleanMdc() {
        stubLockSuccess();
        RabbitEnvelopeSampleConsumer consumer = new RabbitEnvelopeSampleConsumer(objectMapper, distributedLockOperator);
        DelayTaskEnvelope<DelaySampleTriggeredEvent> envelope = DelayTaskEnvelope.of(
                "DELAY_SAMPLE_TASK",
                new DelaySampleTriggeredEvent("ORD-SAMPLE-002", "外殼延遲驗證訊息", 10L, 1700000000000L),
                10000L,
                "trace-env-sample-02"
        );
        String rawJson = objectMapper.writeValueAsString(envelope);

        assertDoesNotThrow(() -> consumer.process(rawJson));
        verify(distributedLockOperator).executeWithLock(
                eq("rabbit:envelope-sample:" + envelope.getTaskId()),
                eq(Duration.ofSeconds(3)),
                any(Runnable.class)
        );
        assertThat(MDC.get(TraceConstants.MDC_TRACE_ID_KEY)).isNull();
    }

    /**
     * Feature: RabbitMQ 外殼消費端分散式鎖逾時保護
     * Scenario: 當相同任務外殼搶鎖逾時時，拋出 LockAcquisitionException 且不洩漏 MDC
     * Given DistributedLockOperator 針對外殼 taskId 鎖鍵拋出 LockAcquisitionException
     * When 呼叫 RabbitEnvelopeSampleConsumer.process(rawJson)
     * Then 應拋出 LockAcquisitionException 且 MDC 不殘留 traceId
     */
    @Test
    @DisplayName("Feature: RabbitEnvelopeSampleConsumer - Scenario: 搶鎖逾時拋出 LockAcquisitionException 並清理 MDC")
    void shouldPropagateLockExceptionOnEnvelopeTimeout() {
        RabbitEnvelopeSampleConsumer consumer = new RabbitEnvelopeSampleConsumer(objectMapper, distributedLockOperator);
        DelayTaskEnvelope<DelaySampleTriggeredEvent> envelope = DelayTaskEnvelope.of(
                "DELAY_SAMPLE_TASK",
                new DelaySampleTriggeredEvent("ORD-SAMPLE-002", "外殼延遲驗證訊息", 10L, 1700000000000L),
                10000L,
                "trace-env-lock-fail"
        );
        String expectedLockKey = "rabbit:envelope-sample:" + envelope.getTaskId();
        doThrow(new LockAcquisitionException(expectedLockKey, "取得分散式鎖逾時"))
                .when(distributedLockOperator).executeWithLock(eq(expectedLockKey), eq(Duration.ofSeconds(3)), any(Runnable.class));
        String rawJson = objectMapper.writeValueAsString(envelope);

        assertThatThrownBy(() -> consumer.process(rawJson))
                .isInstanceOf(LockAcquisitionException.class);
        assertThat(MDC.get(TraceConstants.MDC_TRACE_ID_KEY)).isNull();
    }

    /**
     * 預設模擬分散式鎖成功取得並立即執行傳入之 {@link Runnable}
     */
    private void stubLockSuccess() {
        doAnswer(invocation -> {
            Runnable action = invocation.getArgument(2);
            action.run();
            return null;
        }).when(distributedLockOperator).executeWithLock(anyString(), any(Duration.class), any(Runnable.class));
    }
}
