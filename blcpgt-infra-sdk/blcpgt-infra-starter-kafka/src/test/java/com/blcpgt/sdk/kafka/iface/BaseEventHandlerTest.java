package com.blcpgt.sdk.kafka.iface;

import com.blcpgt.sdk.core.model.BaseEvent;
import com.blcpgt.sdk.kafka.application.contract.EventMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.listener.MessageListenerContainer;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

@DisplayName("BaseEventHandler (內建 @KafkaListener SpEL + Template Method + 冪等擴充預留) 單元測試")
class BaseEventHandlerTest {

    private ObjectMapper objectMapper;

    record PaymentCompletedEvent(String paymentNo, int amount) implements BaseEvent {
    }

    /**
     * 模擬整合冪等去重之子類事件處理器（自動解析泛型型別、採用全域預設 groupId）
     */
    static class IdempotentPaymentEventHandler extends BaseEventHandler<PaymentCompletedEvent> {

        final Set<String> processedEventIds = new HashSet<>();
        final AtomicInteger handleCount = new AtomicInteger(0);
        final AtomicReference<EventMessage<PaymentCompletedEvent>> lastMessage = new AtomicReference<>();
        final AtomicReference<String> capturedMdcTraceId = new AtomicReference<>();
        boolean shouldFail = false;

        IdempotentPaymentEventHandler(ObjectMapper objectMapper) {
            super(objectMapper);
        }

        @Override
        public String getTopic() {
            return "payment-events";
        }

        @Override
        protected boolean isDuplicate(EventMessage<PaymentCompletedEvent> message) {
            return processedEventIds.contains(message.eventId());
        }

        @Override
        protected void handle(EventMessage<PaymentCompletedEvent> message) {
            handleCount.incrementAndGet();
            lastMessage.set(message);
            capturedMdcTraceId.set(MDC.get("traceId"));
            if (shouldFail) {
                throw new IllegalStateException("模擬業務處理失敗");
            }
        }

        @Override
        protected void markProcessed(EventMessage<PaymentCompletedEvent> message) {
            processedEventIds.add(message.eventId());
        }
    }

    /**
     * 模擬自訂 groupId 之第二個子類處理器（驗證同應用多實例 Listener ID 不衝突）
     */
    static class CustomGroupPaymentEventHandler extends BaseEventHandler<PaymentCompletedEvent> {

        CustomGroupPaymentEventHandler(ObjectMapper objectMapper) {
            super(objectMapper);
        }

        @Override
        public String getTopic() {
            return "payment-audit-events";
        }

        @Override
        public String getGroupId() {
            return "custom-audit-group";
        }

        @Override
        protected void handle(EventMessage<PaymentCompletedEvent> message) {
            // no-op
        }
    }

    @Configuration
    @EnableKafka
    static class KafkaListenerTestConfig {

        @Bean
        public ObjectMapper objectMapper() {
            return JsonMapper.builder().build();
        }

        @Bean
        @SuppressWarnings("unchecked")
        public ConcurrentKafkaListenerContainerFactory<String, String> kafkaListenerContainerFactory() {
            ConcurrentKafkaListenerContainerFactory<String, String> factory =
                    new ConcurrentKafkaListenerContainerFactory<>();
            factory.setConsumerFactory(mock(ConsumerFactory.class));
            factory.setAutoStartup(false);
            return factory;
        }

        @Bean
        public IdempotentPaymentEventHandler idempotentPaymentEventHandler(ObjectMapper objectMapper) {
            return new IdempotentPaymentEventHandler(objectMapper);
        }

        @Bean
        public CustomGroupPaymentEventHandler customGroupPaymentEventHandler(ObjectMapper objectMapper) {
            return new CustomGroupPaymentEventHandler(objectMapper);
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
     * Feature: BaseEventHandler 內建 @KafkaListener SpEL 動態註冊驗證
     * Scenario: 同一個 Spring 應用註冊兩個繼承 BaseEventHandler 的子類，無須手寫 @KafkaListener
     * Given 設定 spring.kafka.consumer.group-id=global-demo-group
     *   And 註冊 IdempotentPaymentEventHandler（未覆寫 groupId）與 CustomGroupPaymentEventHandler（自訂 groupId）
     * When 啟動 @EnableKafka 容器
     * Then KafkaListenerEndpointRegistry 應成功註冊兩個獨立 Listener 容器，且 ID 不衝突
     *   And 前者應自動綁定 topic="payment-events"、groupId="global-demo-group"
     *   And 後者應自動綁定 topic="payment-audit-events"、groupId="custom-audit-group"
     */
    @Test
    @DisplayName("驗證 Spring Kafka 透過父類 @KafkaListener SpEL 自動註冊多組子類監聽器且不衝突")
    void shouldAutoRegisterMultipleSubclassesViaParentKafkaListenerSpel() {
        new ApplicationContextRunner()
                .withUserConfiguration(KafkaListenerTestConfig.class)
                .withPropertyValues("spring.kafka.consumer.group-id=global-demo-group")
                .run(context -> {
                    KafkaListenerEndpointRegistry registry = context.getBean(KafkaListenerEndpointRegistry.class);

                    MessageListenerContainer defaultGroupContainer =
                            registry.getListenerContainer("IdempotentPaymentEventHandler");
                    assertThat(defaultGroupContainer).isNotNull();
                    assertThat(defaultGroupContainer.getContainerProperties().getTopics())
                            .containsExactly("payment-events");
                    assertThat(defaultGroupContainer.getGroupId()).isEqualTo("global-demo-group");

                    MessageListenerContainer customGroupContainer =
                            registry.getListenerContainer("CustomGroupPaymentEventHandler");
                    assertThat(customGroupContainer).isNotNull();
                    assertThat(customGroupContainer.getContainerProperties().getTopics())
                            .containsExactly("payment-audit-events");
                    assertThat(customGroupContainer.getGroupId()).isEqualTo("custom-audit-group");
                });
    }

    /**
     * Feature: BaseEventHandler 反序列化、MDC 追蹤與冪等去重
     * Scenario: 同一筆 eventId 連續投遞兩次時，僅首次執行 handle() 並標記已處理，第二次自動略過
     * Given 建立覆寫 isDuplicate() / markProcessed() 之 BaseEventHandler 子類（自動解析泛型型別）
     *   And 序列化一筆 PaymentCompletedEvent("PAY-001", 1500) 之 JSON 封裝
     * When 連續兩次呼叫 handler.onMessage(rawJson, headerTraceIdBytes)
     * Then 首次應執行 handle() 並以 Header 優先還原 MDC traceId，完成後寫入已處理集合並清理 MDC
     *   And 第二次應因 isDuplicate()=true 直接略過，handleCount 仍為 1
     */
    @Test
    @DisplayName("自動推斷泛型、反序列化 JSON、還原/清理 MDC，並支援冪等去重略過重複事件")
    void shouldDeserializeRestoreMdcAndSkipDuplicateEvents() {
        IdempotentPaymentEventHandler handler = new IdempotentPaymentEventHandler(objectMapper);

        EventMessage<PaymentCompletedEvent> envelope = EventMessage.of(
                "PAY-001", "envelope-trace-id", new PaymentCompletedEvent("PAY-001", 1500));
        String rawJson = objectMapper.writeValueAsString(envelope);

        // 第一次透過父類 @KafkaListener 入口 onMessage 處理
        handler.onMessage(rawJson, "header-trace-id".getBytes(StandardCharsets.UTF_8));
        assertEquals(1, handler.handleCount.get());
        assertEquals("PAY-001", handler.lastMessage.get().payload().paymentNo());
        assertEquals(1500, handler.lastMessage.get().payload().amount());
        assertEquals("header-trace-id", handler.capturedMdcTraceId.get());
        assertTrue(handler.processedEventIds.contains(envelope.eventId()));
        assertNull(MDC.get("traceId"));

        // 重複事件投遞 -> 應由 isDuplicate 攔截略過
        handler.onMessage(rawJson, "header-trace-id".getBytes(StandardCharsets.UTF_8));
        assertEquals(1, handler.handleCount.get(), "重複事件不應再次進入 handle()");
        assertNull(MDC.get("traceId"));
    }

    /**
     * Feature: BaseEventHandler 無 Header 時回退 JSON 內建 traceId
     * Scenario: 呼叫單參數 process(rawJson) 時自 JSON 封裝萃取 traceId
     * Given JSON 封裝內含 traceId "json-trace-999"
     * When 呼叫 handler.process(rawJson)
     * Then handle() 執行期間 MDC 應包含 "json-trace-999"，完成後自動清除
     */
    @Test
    @DisplayName("無外部 Header 時自動回退採用 JSON 封裝內的 traceId")
    void shouldFallbackToEnvelopeTraceIdWhenHeaderAbsent() {
        IdempotentPaymentEventHandler handler = new IdempotentPaymentEventHandler(objectMapper);
        EventMessage<PaymentCompletedEvent> envelope = EventMessage.of(
                "PAY-002", "json-trace-999", new PaymentCompletedEvent("PAY-002", 99));
        String rawJson = objectMapper.writeValueAsString(envelope);

        handler.process(rawJson);

        assertEquals("json-trace-999", handler.capturedMdcTraceId.get());
        assertNull(MDC.get("traceId"));
    }

    /**
     * Feature: BaseEventHandler 異常時不誤標記已處理（維持重試與 DLQ 語意）
     * Scenario: 當 handle() 拋出異常時不得呼叫 markProcessed()，並向上重拋異常與清理 MDC
     * Given 子類 handle() 模擬拋出 IllegalStateException
     * When 呼叫 handler.process(rawJson)
     * Then 應原樣拋出 IllegalStateException、processedEventIds 不得包含該 eventId，且 MDC 已清理
     */
    @Test
    @DisplayName("業務處理拋錯時不標記已處理、原樣重拋異常並安全清理 MDC")
    void shouldNotMarkProcessedWhenHandleFails() {
        IdempotentPaymentEventHandler handler = new IdempotentPaymentEventHandler(objectMapper);
        handler.shouldFail = true;

        EventMessage<PaymentCompletedEvent> envelope = EventMessage.of(
                "PAY-ERR", "trace-err", new PaymentCompletedEvent("PAY-ERR", 500));
        String rawJson = objectMapper.writeValueAsString(envelope);

        IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> handler.process(rawJson));
        assertEquals("模擬業務處理失敗", thrown.getMessage());
        assertFalse(handler.processedEventIds.contains(envelope.eventId()), "失敗事件不得誤標記為已處理");
        assertNull(MDC.get("traceId"));
    }

    /**
     * Feature: BaseEventHandler 非法 JSON 防護與顯式事件型別建構子
     * Scenario: 使用雙參數建構子指定事件型別，並驗證空白或毀損 JSON 拋出 IllegalArgumentException
     * Given 使用 super(objectMapper, PaymentCompletedEvent.class) 建立處理器
     * When 傳入空白字串或毀損 JSON
     * Then 應拋出 IllegalArgumentException 快速失敗
     */
    @Test
    @DisplayName("支援顯式事件型別建構子，並於空白或毀損 JSON 時拋出 IllegalArgumentException")
    void shouldRejectBlankOrMalformedJsonAndSupportExplicitEventClass() {
        BaseEventHandler<PaymentCompletedEvent> explicitHandler =
                new BaseEventHandler<>(objectMapper, PaymentCompletedEvent.class) {
                    @Override
                    public String getTopic() {
                        return "explicit-topic";
                    }

                    @Override
                    protected void handle(EventMessage<PaymentCompletedEvent> message) {
                        // no-op
                    }
                };

        assertThrows(IllegalArgumentException.class, () -> explicitHandler.process(""));
        assertThrows(IllegalArgumentException.class, () -> explicitHandler.process("   "));
        assertThrows(IllegalArgumentException.class, () -> explicitHandler.process("{not-valid-json"));
    }
}
