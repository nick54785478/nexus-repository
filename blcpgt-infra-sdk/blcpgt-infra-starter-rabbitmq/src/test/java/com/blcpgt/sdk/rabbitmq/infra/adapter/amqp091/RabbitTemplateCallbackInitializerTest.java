package com.blcpgt.sdk.rabbitmq.infra.adapter.amqp091;

import com.blcpgt.sdk.core.constant.TraceConstants;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

/**
 * {@link RabbitTemplateCallbackInitializer} 單元測試
 *
 * @author blcpgt
 * @since 1.0.0
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RabbitTemplateCallbackInitializer (Confirm / Returns 觀測回呼) 單元測試")
class RabbitTemplateCallbackInitializerTest {

    @Mock
    private RabbitTemplate rabbitTemplate;

    /**
     * Feature: RabbitTemplate ConfirmCallback 與 ReturnsCallback 自動掛載與事件處理
     * Scenario: 容器初始化完成後掛載雙回呼，並安全處理 ACK、NACK 與 Unroutable 退回訊息
     * Given 建立 RabbitTemplateCallbackInitializer
     * When 呼叫 afterSingletonsInstantiated()、handleConfirm() 與 handleReturn()
     * Then 應向 RabbitTemplate 註冊 ConfirmCallback 與 ReturnsCallback 且執行過程不拋出異常
     */
    @Test
    @DisplayName("Feature: Confirm/Returns 回呼 - Scenario: 自動註冊回呼並安全處理 ACK/NACK/Unroutable")
    void shouldInstallCallbacksAndHandleConfirmAndReturnEvents() {
        RabbitTemplateCallbackInitializer initializer = new RabbitTemplateCallbackInitializer(rabbitTemplate);

        initializer.afterSingletonsInstantiated();
        verify(rabbitTemplate).setConfirmCallback(any());
        verify(rabbitTemplate).setReturnsCallback(any());

        MessageProperties props = new MessageProperties();
        props.setHeader(TraceConstants.TRACE_ID_HEADER, "trace-return-001");
        ReturnedMessage returned = new ReturnedMessage(
                new Message(new byte[0], props), 312, "NO_ROUTE", "demo.ex", "bad.key"
        );

        assertDoesNotThrow(() -> initializer.handleConfirm(new CorrelationData("corr-1"), true, null));
        assertDoesNotThrow(() -> initializer.handleConfirm(new CorrelationData("corr-2"), false, "Queue full"));
        assertDoesNotThrow(() -> initializer.handleReturn(returned));
    }

    /**
     * Feature: 下游已自訂回呼時安全讓位
     * Scenario: 當 RabbitTemplate 因已設定過回呼而拋出 IllegalStateException 時，安全吞除不阻斷啟動
     * Given RabbitTemplate.setConfirmCallback / setReturnsCallback 拋出 IllegalStateException
     * When 呼叫 afterSingletonsInstantiated()
     * Then 不應向上拋出異常，保留下游自訂回呼設定
     */
    @Test
    @DisplayName("Feature: Confirm/Returns 回呼 - Scenario: 下游已自訂回呼時安全讓位不阻斷啟動")
    void shouldYieldGracefullyWhenCustomCallbacksAlreadyConfigured() {
        doThrow(new IllegalStateException("Only one ConfirmCallback is supported"))
                .when(rabbitTemplate).setConfirmCallback(any());
        doThrow(new IllegalStateException("Only one ReturnsCallback is supported"))
                .when(rabbitTemplate).setReturnsCallback(any());

        RabbitTemplateCallbackInitializer initializer = new RabbitTemplateCallbackInitializer(rabbitTemplate);
        assertDoesNotThrow(initializer::afterSingletonsInstantiated);
    }
}
