package com.blcpgt.sdk.kafka.config;

import com.blcpgt.sdk.kafka.application.port.KafkaMessagePublisher;
import com.blcpgt.sdk.core.model.BaseEvent;
import com.blcpgt.sdk.kafka.infra.adapter.KafkaMessagePublisherImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

@DisplayName("KafkaSdkAutoConfiguration 自動裝配測試")
class KafkaSdkAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(KafkaSdkAutoConfiguration.class));

    @Configuration
    static class MockKafkaConfig {
        @Bean
        @SuppressWarnings("unchecked")
        public KafkaTemplate<String, Object> kafkaTemplate() {
            return mock(KafkaTemplate.class);
        }
    }

    @Configuration
    static class CustomObjectMapperConfig {
        @Bean
        public ObjectMapper customObjectMapper() {
            return JsonMapper.builder().build();
        }
    }

    @Configuration
    static class CustomPublisherConfig {
        @Bean
        public KafkaMessagePublisher customKafkaMessagePublisher() {
            return new KafkaMessagePublisher() {
                @Override
                public <E extends BaseEvent> void publish(String topic, String targetId, E event) {
                    // 下游自訂覆蓋實作
                }
            };
        }
    }

    /**
     * Feature: Kafka SDK 自動裝配（無 ObjectMapper Bean 降級建立預設 JsonMapper）
     * Scenario: 存在 KafkaTemplate 且 enabled=true（預設）時自動註冊預設實作
     * Given 容器內存在 KafkaTemplate Bean，未額外註冊 ObjectMapper Bean
     * When 啟動 KafkaSdkAutoConfiguration
     * Then 應自動裝配 KafkaSdkProperties 與 KafkaMessagePublisherImpl
     */
    @Test
    @DisplayName("預設啟用且無 ObjectMapper Bean 時自動降級建立 JsonMapper 並裝配 KafkaMessagePublisherImpl")
    void shouldAutoConfigureDefaultPublisherWhenEnabled() {
        contextRunner
                .withUserConfiguration(MockKafkaConfig.class)
                .run(context -> {
                    assertThat(context).hasSingleBean(KafkaSdkProperties.class);
                    assertThat(context).hasSingleBean(KafkaMessagePublisher.class);
                    assertThat(context.getBean(KafkaMessagePublisher.class))
                            .isInstanceOf(KafkaMessagePublisherImpl.class);
                });
    }

    /**
     * Feature: Kafka SDK 自動複用容器內 Jackson ObjectMapper
     * Scenario: 容器內已存在自訂 ObjectMapper Bean 時自動裝配成功
     * Given 容器內存在 KafkaTemplate 與自訂 ObjectMapper Bean
     * When 啟動 KafkaSdkAutoConfiguration
     * Then 應正常裝配 KafkaMessagePublisherImpl
     */
    @Test
    @DisplayName("容器內存在 Jackson ObjectMapper Bean 時正常自動裝配")
    void shouldAutoConfigureUsingContainerObjectMapper() {
        contextRunner
                .withUserConfiguration(MockKafkaConfig.class, CustomObjectMapperConfig.class)
                .run(context -> {
                    assertThat(context).hasSingleBean(ObjectMapper.class);
                    assertThat(context).hasSingleBean(KafkaMessagePublisher.class);
                    assertThat(context.getBean(KafkaMessagePublisher.class))
                            .isInstanceOf(KafkaMessagePublisherImpl.class);
                });
    }

    /**
     * Feature: Kafka SDK 停用開關
     * Scenario: 設定 blcpgt.kafka.enabled=false 時不載入任何 SDK Bean
     * Given 設定 blcpgt.kafka.enabled=false
     * When 啟動 KafkaSdkAutoConfiguration
     * Then 容器不應註冊 KafkaMessagePublisher Bean
     */
    @Test
    @DisplayName("當 blcpgt.kafka.enabled=false 時不裝配 Bean")
    void shouldNotAutoConfigureWhenDisabled() {
        contextRunner
                .withUserConfiguration(MockKafkaConfig.class)
                .withPropertyValues("blcpgt.kafka.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(KafkaMessagePublisher.class));
    }

    /**
     * Feature: Kafka SDK 下游自訂覆蓋 (@ConditionalOnMissingBean)
     * Scenario: 下游微服務已自行宣告 KafkaMessagePublisher Bean 時，SDK 讓位不覆蓋
     * Given 容器內已註冊 CustomPublisherConfig 的自訂實作
     * When 啟動 KafkaSdkAutoConfiguration
     * Then 容器應保留下游自訂實作，不註冊 KafkaMessagePublisherImpl
     */
    @Test
    @DisplayName("下游自訂 KafkaMessagePublisher Bean 時應自動讓位不覆蓋")
    void shouldBackOffWhenCustomPublisherBeanExists() {
        contextRunner
                .withUserConfiguration(MockKafkaConfig.class, CustomPublisherConfig.class)
                .run(context -> {
                    assertThat(context).hasSingleBean(KafkaMessagePublisher.class);
                    assertThat(context.getBean(KafkaMessagePublisher.class))
                            .isNotInstanceOf(KafkaMessagePublisherImpl.class);
                });
    }
}
