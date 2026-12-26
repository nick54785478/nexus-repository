package com.blcpgt.sdk.rabbitmq.config;

import com.blcpgt.sdk.core.model.BaseEvent;
import com.blcpgt.sdk.rabbitmq.application.port.RabbitDelayPublisher;
import com.blcpgt.sdk.rabbitmq.application.port.RabbitMessagePublisher;
import com.blcpgt.sdk.rabbitmq.infra.adapter.amqp091.RabbitDelayPublisherImpl;
import com.blcpgt.sdk.rabbitmq.infra.adapter.amqp091.RabbitMessagePublisherImpl;
import com.blcpgt.sdk.rabbitmq.infra.adapter.amqp091.RabbitTemplateCallbackInitializer;
import com.blcpgt.sdk.rabbitmq.infra.adapter.amqp10.RabbitAmqp10DelayPublisherImpl;
import com.blcpgt.sdk.rabbitmq.infra.adapter.amqp10.RabbitAmqp10MessagePublisherImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.config.ContainerCustomizer;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.listener.SimpleMessageListenerContainer;
import org.springframework.amqp.rabbit.retry.MessageRecoverer;
import org.springframework.amqp.rabbit.retry.RejectAndDontRequeueRecoverer;
import org.springframework.amqp.rabbit.retry.RepublishMessageRecoverer;
import org.springframework.amqp.rabbitmq.client.AmqpConnectionFactory;
import org.springframework.amqp.rabbitmq.client.RabbitAmqpTemplate;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

@DisplayName("RabbitSdkAutoConfiguration 全能力自動裝配測試 (雙協議 + Jackson 3 + 回呼 + 毒丸防護)")
class RabbitSdkAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    RabbitMessageConverterAutoConfiguration.class,
                    RabbitSdkAutoConfiguration.class
            ));

    @Configuration
    static class MockRabbit091Config {
        @Bean
        public RabbitTemplate rabbitTemplate() {
            return mock(RabbitTemplate.class);
        }
    }

    @Configuration
    static class MockRabbitAmqp10TemplateConfig {
        @Bean
        public RabbitAmqpTemplate rabbitAmqpTemplate() {
            return mock(RabbitAmqpTemplate.class);
        }
    }

    @Configuration
    static class MockRabbitAmqp10ConnectionFactoryConfig {
        @Bean
        public AmqpConnectionFactory amqpConnectionFactory() {
            return mock(AmqpConnectionFactory.class);
        }
    }

    @Configuration
    static class CustomPublisherConfig {
        @Bean
        public RabbitDelayPublisher customRabbitDelayPublisher() {
            return new RabbitDelayPublisher() {
                @Override
                public <E extends BaseEvent> void publishDelayed(String queueOrRoutingKey, E event, long delayMillis) {
                    // 下游自訂覆蓋實作
                }
            };
        }
    }

    /**
     * Feature: RabbitMQ 預設 AMQP 0.9.1 全套自動裝配
     * Scenario: 未指定 protocol 時自動裝配 Jackson 3 Converter、延遲與即時發布器、回呼掛載器與預設毒丸防護
     */
    @Test
    @DisplayName("預設協議 (amqp-0-9-1) 自動裝配 Jackson 3 Converter、雙發布器、回呼與 RejectAndDontRequeueRecoverer")
    @SuppressWarnings("unchecked")
    void shouldAutoConfigureAmqp091FullSuiteByDefault() {
        contextRunner
                .withUserConfiguration(MockRabbit091Config.class)
                .run(context -> {
                    assertThat(context).hasSingleBean(RabbitSdkProperties.class);
                    assertThat(context.getBean(RabbitSdkProperties.class).getProtocol())
                            .isEqualTo(RabbitSdkProperties.Protocol.AMQP_0_9_1);
                    assertThat(context).hasSingleBean(MessageConverter.class);
                    assertThat(context.getBean(MessageConverter.class))
                            .isInstanceOf(JacksonJsonMessageConverter.class);
                    assertThat(context.getBean(RabbitDelayPublisher.class))
                            .isInstanceOf(RabbitDelayPublisherImpl.class);
                    assertThat(context.getBean(RabbitMessagePublisher.class))
                            .isInstanceOf(RabbitMessagePublisherImpl.class);
                    assertThat(context).hasSingleBean(RabbitTemplateCallbackInitializer.class);
                    assertThat(context.getBean(MessageRecoverer.class))
                            .isInstanceOf(RejectAndDontRequeueRecoverer.class);

                    ContainerCustomizer<SimpleMessageListenerContainer> customizer =
                            context.getBean("blcpgtRabbitContainerCustomizer", ContainerCustomizer.class);
                    SimpleMessageListenerContainer mockContainer = mock(SimpleMessageListenerContainer.class);
                    customizer.configure(mockContainer);
                    verify(mockContainer).setDefaultRequeueRejected(false);
                });
    }

    /**
     * Feature: RabbitMQ AMQP 1.0 協議切換自動裝配 (直接提供 RabbitAmqpTemplate)
     * Scenario: 設定 blcpgt.rabbitmq.protocol=amqp-1-0 時同步切換延遲與即時發布器為 AMQP 1.0 實作
     */
    @Test
    @DisplayName("當 blcpgt.rabbitmq.protocol=amqp-1-0 時自動切換延遲與即時發布器為 AMQP 1.0 實作")
    void shouldAutoConfigureAmqp10PublishersWhenProtocolSwitched() {
        contextRunner
                .withUserConfiguration(MockRabbit091Config.class, MockRabbitAmqp10TemplateConfig.class)
                .withPropertyValues("blcpgt.rabbitmq.protocol=amqp-1-0")
                .run(context -> {
                    assertThat(context.getBean(RabbitSdkProperties.class).getProtocol())
                            .isEqualTo(RabbitSdkProperties.Protocol.AMQP_1_0);
                    assertThat(context.getBean(RabbitDelayPublisher.class))
                            .isInstanceOf(RabbitAmqp10DelayPublisherImpl.class);
                    assertThat(context.getBean(RabbitMessagePublisher.class))
                            .isInstanceOf(RabbitAmqp10MessagePublisherImpl.class);
                });
    }

    /**
     * Feature: RabbitMQ AMQP 1.0 自動裝配 RabbitAmqpTemplate
     * Scenario: 下游僅提供 AmqpConnectionFactory 時，SDK 自動建立 RabbitAmqpTemplate 並裝配雙發布器
     */
    @Test
    @DisplayName("AMQP 1.0 模式僅提供 AmqpConnectionFactory 時，自動建立 RabbitAmqpTemplate 與雙發布實作")
    void shouldAutoCreateRabbitAmqpTemplateFromConnectionFactory() {
        contextRunner
                .withUserConfiguration(MockRabbitAmqp10ConnectionFactoryConfig.class)
                .withPropertyValues("blcpgt.rabbitmq.protocol=amqp-1-0")
                .run(context -> {
                    assertThat(context).hasSingleBean(RabbitAmqpTemplate.class);
                    assertThat(context.getBean(RabbitDelayPublisher.class))
                            .isInstanceOf(RabbitAmqp10DelayPublisherImpl.class);
                    assertThat(context.getBean(RabbitMessagePublisher.class))
                            .isInstanceOf(RabbitAmqp10MessagePublisherImpl.class);
                });
    }

    /**
     * Feature: 毒丸訊息切換為 RepublishMessageRecoverer 死信轉發模式與關閉回呼開關
     * Scenario: 設定 republish-to-dlq=true 與 confirm-callback-enabled=false 時裝配對應策略
     */
    @Test
    @DisplayName("啟用 republish-to-dlq=true 時裝配 RepublishMessageRecoverer，關閉 confirm-callback 時略過掛載")
    void shouldAutoConfigureRepublishRecovererAndRespectConfirmToggle() {
        contextRunner
                .withUserConfiguration(MockRabbit091Config.class)
                .withPropertyValues(
                        "blcpgt.rabbitmq.confirm-callback-enabled=false",
                        "blcpgt.rabbitmq.recovery.republish-to-dlq=true",
                        "blcpgt.rabbitmq.dead-letter-exchange=custom.dlx",
                        "blcpgt.rabbitmq.recovery.dead-letter-routing-key=custom.dlq"
                )
                .run(context -> {
                    assertThat(context).doesNotHaveBean(RabbitTemplateCallbackInitializer.class);
                    assertThat(context.getBean(MessageRecoverer.class))
                            .isInstanceOf(RepublishMessageRecoverer.class);
                });
    }

    /**
     * Feature: RabbitMQ SDK 停用開關
     * Scenario: 設定 blcpgt.rabbitmq.enabled=false 時不裝配任何 SDK Bean
     */
    @Test
    @DisplayName("當 blcpgt.rabbitmq.enabled=false 時不裝配 Bean")
    void shouldNotAutoConfigureWhenDisabled() {
        contextRunner
                .withUserConfiguration(MockRabbit091Config.class, MockRabbitAmqp10TemplateConfig.class)
                .withPropertyValues("blcpgt.rabbitmq.enabled=false")
                .run(context -> {
                    assertThat(context).doesNotHaveBean(MessageConverter.class);
                    assertThat(context).doesNotHaveBean(RabbitDelayPublisher.class);
                    assertThat(context).doesNotHaveBean(RabbitMessagePublisher.class);
                });
    }

    /**
     * Feature: RabbitMQ SDK 下游自訂覆蓋
     * Scenario: 下游自行宣告 RabbitDelayPublisher Bean 時自動讓位不覆蓋
     */
    @Test
    @DisplayName("下游自訂 RabbitDelayPublisher Bean 時自動讓位不覆蓋")
    void shouldBackOffWhenCustomPublisherBeanExists() {
        contextRunner
                .withUserConfiguration(MockRabbit091Config.class, CustomPublisherConfig.class)
                .run(context -> {
                    assertThat(context).hasSingleBean(RabbitDelayPublisher.class);
                    assertThat(context.getBean(RabbitDelayPublisher.class))
                            .isNotInstanceOf(RabbitDelayPublisherImpl.class);
                });
    }
}
