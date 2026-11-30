package com.infra.kafka.config;

import com.infra.common.port.messaging.DomainEventPublisherPort;
import com.infra.common.port.messaging.MessagePublisherPort;
import com.infra.kafka.template.InfraKafkaTemplate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

@DisplayName("KafkaStarterAutoConfiguration 自動裝配測試")
class KafkaStarterAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(KafkaStarterAutoConfiguration.class));

    @Configuration
    static class MockKafkaConfig {
        @Bean
        @SuppressWarnings("unchecked")
        public KafkaTemplate<String, Object> kafkaTemplate() {
            return mock(KafkaTemplate.class);
        }
    }

    @Test
    @DisplayName("存在 KafkaTemplate 且 enabled=true 時成功裝配全部 Beans")
    void testAutoConfigurationEnabled() {
        contextRunner
                .withUserConfiguration(MockKafkaConfig.class)
                .run(context -> {
                    assertThat(context).hasSingleBean(InfraKafkaProperties.class);
                    assertThat(context).hasSingleBean(InfraKafkaTemplate.class);
                    assertThat(context).hasSingleBean(DomainEventPublisherPort.class);
                    assertThat(context).hasSingleBean(MessagePublisherPort.class);
                });
    }

    @Test
    @DisplayName("當配置 infra.kafka.enabled=false 時不載入裝配")
    void testAutoConfigurationDisabled() {
        contextRunner
                .withUserConfiguration(MockKafkaConfig.class)
                .withPropertyValues("infra.kafka.enabled=false")
                .run(context -> {
                    assertThat(context).doesNotHaveBean(InfraKafkaTemplate.class);
                    assertThat(context).doesNotHaveBean(DomainEventPublisherPort.class);
                    assertThat(context).doesNotHaveBean(MessagePublisherPort.class);
                });
    }
}
