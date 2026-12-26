package com.blcpgt.sdk.rabbitmq.iface;

import com.blcpgt.sdk.core.constant.TraceConstants;
import com.blcpgt.sdk.core.model.BaseEvent;
import com.blcpgt.sdk.rabbitmq.application.contract.DelayTaskEnvelope;
import com.blcpgt.sdk.rabbitmq.application.port.RabbitDelayPublisher;
import com.blcpgt.sdk.rabbitmq.config.RabbitSdkAutoConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageListenerContainer;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.listener.RabbitListenerEndpointRegistry;
import org.springframework.amqp.rabbit.listener.SimpleMessageListenerContainer;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * {@link BaseEventListener} 單元測試
 *
 * @author blcpgt
 * @since 1.0.0
 */
@DisplayName("BaseEventListener (內建 @RabbitListener SpEL + Template Method + 冪等預留) 單元測試")
class BaseEventListenerTest {

    private ObjectMapper objectMapper;

    record OrderTimeoutEvent(String orderNo, String reason) implements BaseEvent {
    }

    /**
     * 模擬整合冪等去重之純業務事件監聽器
     */
    static class IdempotentOrderTimeoutListener extends BaseEventListener<OrderTimeoutEvent> {

        final Set<String> processedOrders = new HashSet<>();
        final AtomicInteger handleCount = new AtomicInteger(0);
        final AtomicReference<OrderTimeoutEvent> lastEvent = new AtomicReference<>();
        final AtomicReference<String> capturedMdcTraceId = new AtomicReference<>();
        boolean shouldFail = false;

        IdempotentOrderTimeoutListener(ObjectMapper objectMapper) {
            super(objectMapper);
        }

        @Override
        public String getQueue() {
            return "order.timeout.work.queue";
        }

        @Override
        protected boolean isDuplicate(OrderTimeoutEvent event) {
            return processedOrders.contains(event.orderNo());
        }

        @Override
        protected void handle(OrderTimeoutEvent event) {
            handleCount.incrementAndGet();
            lastEvent.set(event);
            capturedMdcTraceId.set(MDC.get(TraceConstants.MDC_TRACE_ID_KEY));
            if (shouldFail) {
                throw new IllegalStateException("模擬延遲任務處理失敗");
            }
        }

        @Override
        protected void markProcessed(OrderTimeoutEvent event) {
            processedOrders.add(event.orderNo());
        }
    }

    /**
     * 模擬巢狀泛型 DelayTaskEnvelope<OrderTimeoutEvent> 監聽器
     */
    static class OrderEnvelopeDelayListener extends BaseEventListener<DelayTaskEnvelope<OrderTimeoutEvent>> {

        final AtomicReference<DelayTaskEnvelope<OrderTimeoutEvent>> lastEnvelope = new AtomicReference<>();
        final AtomicReference<String> capturedMdcTraceId = new AtomicReference<>();

        OrderEnvelopeDelayListener(ObjectMapper objectMapper) {
            super(objectMapper);
        }

        @Override
        public String getQueue() {
            return "order.envelope.work.queue";
        }

        @Override
        protected void handle(DelayTaskEnvelope<OrderTimeoutEvent> envelope) {
            lastEnvelope.set(envelope);
            capturedMdcTraceId.set(MDC.get(TraceConstants.MDC_TRACE_ID_KEY));
        }
    }

    @Configuration
    @EnableRabbit
    static class RabbitListenerTestConfig {

        @Bean
        public ObjectMapper objectMapper() {
            return JsonMapper.builder().build();
        }

        @Bean
        public SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory() {
            SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
            factory.setConnectionFactory(mock(ConnectionFactory.class));
            factory.setAutoStartup(false);
            return factory;
        }

        @Bean
        public IdempotentOrderTimeoutListener idempotentOrderTimeoutListener(ObjectMapper objectMapper) {
            return new IdempotentOrderTimeoutListener(objectMapper);
        }

        @Bean
        public OrderEnvelopeDelayListener orderEnvelopeDelayListener(ObjectMapper objectMapper) {
            return new OrderEnvelopeDelayListener(objectMapper);
        }
    }

    @BeforeEach
    void setUp() {
        objectMapper = JsonMapper.builder().build();
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    /**
     * Feature: BaseEventListener 內建 @RabbitListener SpEL 動態註冊驗證
     * Scenario: 同一個 Spring 應用註冊兩個繼承 BaseEventListener 的子類，無須手寫 @RabbitListener
     * Given 註冊 IdempotentOrderTimeoutListener 與 OrderEnvelopeDelayListener
     * When 啟動 @EnableRabbit 容器
     * Then RabbitListenerEndpointRegistry 應成功註冊兩個獨立容器且 ID 不衝突
     *   And 前者應綁定 queue="order.timeout.work.queue"，後者應綁定 queue="order.envelope.work.queue"
     */
    @Test
    @DisplayName("Feature: RabbitListenerConfigurer 自動註冊 - Scenario: 同應用多子類自動註冊且不衝突")
    void shouldAutoRegisterMultipleSubclassesViaRabbitListenerConfigurer() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(RabbitSdkAutoConfiguration.class))
                .withUserConfiguration(RabbitListenerTestConfig.class)
                .run(context -> {
                    RabbitListenerEndpointRegistry registry = context.getBean(RabbitListenerEndpointRegistry.class);

                    MessageListenerContainer first = registry.getListenerContainer("IdempotentOrderTimeoutListener");
                    assertThat(first).isInstanceOf(SimpleMessageListenerContainer.class);
                    assertThat(((SimpleMessageListenerContainer) first).getQueueNames())
                            .containsExactly("order.timeout.work.queue");

                    MessageListenerContainer second = registry.getListenerContainer("OrderEnvelopeDelayListener");
                    assertThat(second).isInstanceOf(SimpleMessageListenerContainer.class);
                    assertThat(((SimpleMessageListenerContainer) second).getQueueNames())
                            .containsExactly("order.envelope.work.queue");
                });
    }

    /**
     * Feature: BaseEventListener 消費 AMQP Message、還原 MDC 與冪等去重
     * Scenario: 相同訂單事件連續投遞兩次時，首次處理並標記，第二次由 isDuplicate 略過
     * Given 建立攜帶 X-Trace-Id="header-trace-rmq" 與 OrderTimeoutEvent JSON 的 AMQP Message
     * When 連續兩次呼叫 listener.onMessage(message)
     * Then 首次應正確反序列化事件、還原 MDC、標記已處理並清理 MDC
     *   And 第二次應略過 handle()，handleCount 維持為 1
     */
    @Test
    @DisplayName("Feature: BaseEventListener - Scenario: 反序列化 AMQP Message、透傳 MDC 並支援冪等略過")
    void shouldDeserializeMessageRestoreMdcAndSkipDuplicates() {
        IdempotentOrderTimeoutListener listener = new IdempotentOrderTimeoutListener(objectMapper);
        OrderTimeoutEvent event = new OrderTimeoutEvent("ORD-2026-001", "UNPAID_TIMEOUT");
        byte[] body = objectMapper.writeValueAsString(event).getBytes(StandardCharsets.UTF_8);

        MessageProperties props = new MessageProperties();
        props.setHeader(RabbitDelayPublisher.TRACE_HEADER, "header-trace-rmq");
        Message amqpMessage = new Message(body, props);

        listener.onMessage(amqpMessage);
        assertEquals(1, listener.handleCount.get());
        assertEquals("ORD-2026-001", listener.lastEvent.get().orderNo());
        assertEquals("UNPAID_TIMEOUT", listener.lastEvent.get().reason());
        assertEquals("header-trace-rmq", listener.capturedMdcTraceId.get());
        assertTrue(listener.processedOrders.contains("ORD-2026-001"));
        assertNull(MDC.get(TraceConstants.MDC_TRACE_ID_KEY));

        // 重複投遞 -> 應由 isDuplicate 略過
        listener.onMessage(amqpMessage);
        assertEquals(1, listener.handleCount.get());
        assertNull(MDC.get(TraceConstants.MDC_TRACE_ID_KEY));
    }

    /**
     * Feature: BaseEventListener 巢狀泛型 DelayTaskEnvelope 反序列化與 traceId 退避讀取
     * Scenario: 當無外部 AMQP Header 時，完整反序列化 DelayTaskEnvelope<OrderTimeoutEvent> 並沿用外殼 traceId
     * Given 序列化包含 OrderTimeoutEvent 載荷與 traceId="envelope-trace-777" 之 DelayTaskEnvelope JSON
     * When 呼叫 listener.process(rawJson)
     * Then payload 應為強型別 OrderTimeoutEvent，且執行期間 MDC traceId 應為 "envelope-trace-777"
     */
    @Test
    @DisplayName("Feature: BaseEventListener - Scenario: 支援巢狀泛型 DelayTaskEnvelope<E> 並退避讀取外殼 traceId")
    void shouldDeserializeNestedDelayTaskEnvelopeAndFallbackTraceId() {
        OrderEnvelopeDelayListener listener = new OrderEnvelopeDelayListener(objectMapper);
        DelayTaskEnvelope<OrderTimeoutEvent> envelope = DelayTaskEnvelope.of(
                "ORDER_AUTO_CANCEL",
                new OrderTimeoutEvent("ORD-ENV-01", "EXPIRED"),
                15000L,
                "envelope-trace-777"
        );
        String rawJson = objectMapper.writeValueAsString(envelope);

        listener.process(rawJson);

        DelayTaskEnvelope<OrderTimeoutEvent> received = listener.lastEnvelope.get();
        assertThat(received).isNotNull();
        assertThat(received.getTaskType()).isEqualTo("ORDER_AUTO_CANCEL");
        assertThat(received.getPayload()).isInstanceOf(OrderTimeoutEvent.class);
        assertThat(received.getPayload().orderNo()).isEqualTo("ORD-ENV-01");
        assertEquals("envelope-trace-777", listener.capturedMdcTraceId.get());
        assertNull(MDC.get(TraceConstants.MDC_TRACE_ID_KEY));
    }

    /**
     * Feature: BaseEventListener 異常時不誤標記已處理
     * Scenario: handle() 拋出異常時不得執行 markProcessed()，並原樣重拋異常且清理 MDC
     * Given 子類 handle() 模擬拋出 IllegalStateException
     * When 呼叫 listener.process(rawJson, "trace-fail")
     * Then 應拋出 IllegalStateException、processedOrders 不得包含該單號，且 MDC 已清空
     */
    @Test
    @DisplayName("Feature: BaseEventListener - Scenario: 業務異常時不誤標記已處理並安全清理 MDC")
    void shouldNotMarkProcessedWhenHandleThrows() {
        IdempotentOrderTimeoutListener listener = new IdempotentOrderTimeoutListener(objectMapper);
        listener.shouldFail = true;
        String rawJson = objectMapper.writeValueAsString(new OrderTimeoutEvent("ORD-ERR-01", "FAIL"));

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> listener.process(rawJson, "trace-fail"));

        assertEquals("模擬延遲任務處理失敗", thrown.getMessage());
        assertFalse(listener.processedOrders.contains("ORD-ERR-01"));
        assertNull(MDC.get(TraceConstants.MDC_TRACE_ID_KEY));
    }

    /**
     * Feature: BaseEventListener 非法 JSON 防護與顯式事件型別建構子
     * Scenario: 傳入空白或毀損 JSON 時拋出 IllegalArgumentException 快速失敗
     * Given 使用雙參數建構子 super(objectMapper, OrderTimeoutEvent.class) 建立監聽器
     * When 呼叫 process("")、process("   ") 或 process("{invalid")
     * Then 皆應拋出 IllegalArgumentException
     */
    @Test
    @DisplayName("Feature: BaseEventListener - Scenario: 顯式型別建構子與非法 JSON 快速失敗防護")
    void shouldRejectBlankOrMalformedJsonAndSupportExplicitClassConstructor() {
        BaseEventListener<OrderTimeoutEvent> explicitListener =
                new BaseEventListener<>(objectMapper, OrderTimeoutEvent.class) {
                    @Override
                    public String getQueue() {
                        return "explicit.queue";
                    }

                    @Override
                    protected void handle(OrderTimeoutEvent event) {
                        // no-op
                    }
                };

        assertThrows(IllegalArgumentException.class, () -> explicitListener.process(""));
        assertThrows(IllegalArgumentException.class, () -> explicitListener.process("   "));
        assertThrows(IllegalArgumentException.class, () -> explicitListener.process("{not-json"));
    }
}
