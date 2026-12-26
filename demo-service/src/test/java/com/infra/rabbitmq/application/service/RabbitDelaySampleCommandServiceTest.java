package com.infra.rabbitmq.application.service;

import com.infra.rabbitmq.application.contract.DelaySampleDispatchedResult;
import com.infra.rabbitmq.application.contract.DelaySampleTriggeredEvent;
import com.infra.rabbitmq.application.contract.DispatchDelaySampleCommand;
import com.infra.rabbitmq.application.port.out.DelaySamplePublisherPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * RabbitMQ 延遲範例命令服務單元測試 (UseCase Mandatory Tests)
 * <p>
 * 驗證應用層僅透過出站埠 {@link DelaySamplePublisherPort} 協調延遲事件派發，完全解耦底層基礎設施技術。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RabbitDelaySampleCommandService UseCase 單元測試")
class RabbitDelaySampleCommandServiceTest {

    @Mock
    private DelaySamplePublisherPort delaySamplePublisherPort;

    private RabbitDelaySampleCommandService commandService;

    @BeforeEach
    void setUp() {
        commandService = new RabbitDelaySampleCommandService(delaySamplePublisherPort);
    }

    /**
     * Feature: RabbitMQ Sample 直接投遞 BaseEvent 延遲事件
     * Scenario: 使用者以 useEnvelope=false 派發 5 秒延遲事件
     * Given 出站埠協議為 AMQP_0_9_1 且指令指定 bizId="ORD-SAMPLE-01"、delaySeconds=5
     * When 呼叫 DispatchDelaySampleUseCase.dispatch()
     * Then 應透過 DelaySamplePublisherPort.publishEvent(event, 5000L) 投遞
     *   And 回傳結果 DTO 的 dispatchMode 應為 "BASE_EVENT"、protocol 為 "AMQP_0_9_1"
     */
    @Test
    @DisplayName("Feature: RabbitMQ Sample - Scenario: 成功以 BaseEvent 模式派發延遲事件")
    void shouldDispatchBaseEventSuccessfully() {
        // Given
        when(delaySamplePublisherPort.getActiveProtocol()).thenReturn("AMQP_0_9_1");
        when(delaySamplePublisherPort.getAdapterName()).thenReturn("RabbitDelayPublisherImpl");
        when(delaySamplePublisherPort.getTargetQueue()).thenReturn("sample.delay.ttl.queue");

        DispatchDelaySampleCommand command = new DispatchDelaySampleCommand(
                "ORD-SAMPLE-01", "測試 BaseEvent 延遲", 5L, false
        );

        // When
        DelaySampleDispatchedResult result = commandService.dispatch(command);

        // Then
        assertThat(result.bizId()).isEqualTo("ORD-SAMPLE-01");
        assertThat(result.delaySeconds()).isEqualTo(5L);
        assertThat(result.protocol()).isEqualTo("AMQP_0_9_1");
        assertThat(result.adapterName()).isEqualTo("RabbitDelayPublisherImpl");
        assertThat(result.dispatchMode()).isEqualTo("BASE_EVENT");

        ArgumentCaptor<DelaySampleTriggeredEvent> captor = ArgumentCaptor.forClass(DelaySampleTriggeredEvent.class);
        verify(delaySamplePublisherPort).publishEvent(captor.capture(), eq(5000L));
        assertThat(captor.getValue().getBizId()).isEqualTo("ORD-SAMPLE-01");
        assertThat(captor.getValue().getContent()).isEqualTo("測試 BaseEvent 延遲");
    }

    /**
     * Feature: RabbitMQ Sample 封裝 DelayTaskEnvelope 投遞延遲事件
     * Scenario: 當協議為 AMQP_1_0 且 useEnvelope=true，未指定 bizId 與 delaySeconds 時採用預設值
     * Given 出站埠協議為 AMQP_1_0 且指令傳入空白 bizId、delaySeconds=0、useEnvelope=true
     * When 呼叫 DispatchDelaySampleUseCase.dispatch()
     * Then 應自動補齊 RMQ-SAMPLE-* 標識與預設 10 秒延遲，並委派至 DelaySamplePublisherPort.publishEnvelope()
     *   And 回傳結果的 dispatchMode 應為 "DELAY_TASK_ENVELOPE"、protocol 為 "AMQP_1_0"
     */
    @Test
    @DisplayName("Feature: RabbitMQ Sample - Scenario: 成功以 DelayTaskEnvelope 模式於 AMQP 1.0 派發並補齊預設值")
    void shouldDispatchDelayTaskEnvelopeWithDefaults() {
        // Given
        when(delaySamplePublisherPort.getActiveProtocol()).thenReturn("AMQP_1_0");
        when(delaySamplePublisherPort.getAdapterName()).thenReturn("RabbitAmqp10DelayPublisherImpl");
        when(delaySamplePublisherPort.getTargetQueue()).thenReturn("sample.delay.ttl.queue");

        DispatchDelaySampleCommand command = new DispatchDelaySampleCommand("", "", 0L, true);

        // When
        DelaySampleDispatchedResult result = commandService.dispatch(command);

        // Then
        assertThat(result.bizId()).startsWith("RMQ-SAMPLE-");
        assertThat(result.delaySeconds()).isEqualTo(10L);
        assertThat(result.protocol()).isEqualTo("AMQP_1_0");
        assertThat(result.adapterName()).isEqualTo("RabbitAmqp10DelayPublisherImpl");
        assertThat(result.dispatchMode()).isEqualTo("DELAY_TASK_ENVELOPE");

        ArgumentCaptor<DelaySampleTriggeredEvent> captor = ArgumentCaptor.forClass(DelaySampleTriggeredEvent.class);
        verify(delaySamplePublisherPort).publishEnvelope(
                eq("DELAY_SAMPLE_TASK"),
                captor.capture(),
                eq(10000L),
                isNull()
        );
        assertThat(captor.getValue().getBizId()).isEqualTo(result.bizId());
        assertThat(captor.getValue().getDelaySeconds()).isEqualTo(10L);
    }
}
