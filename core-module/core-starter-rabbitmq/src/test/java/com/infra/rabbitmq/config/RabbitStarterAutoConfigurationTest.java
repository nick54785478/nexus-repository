package com.infra.rabbitmq.config;

import com.infra.common.port.messaging.DelayQueuePublisherPort;
import com.infra.rabbitmq.template.InfraRabbitTemplate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

@DisplayName("RabbitStarterAutoConfiguration 自動裝配測試")
class RabbitStarterAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(RabbitStarterAutoConfiguration.class));

    @Configuration
    static class MockRabbitConfig {
        @Bean
        public RabbitTemplate rabbitTemplate() {
            return mock(RabbitTemplate.class);
        }
    }

    @Test
    @DisplayName("存在 RabbitTemplate 且 enabled=true 時成功裝配全部 Beans")
    void testAutoConfigurationEnabled() {
        contextRunner
                .withUserConfiguration(MockRabbitConfig.class)
                .run(context -> {
                    assertThat(context).hasSingleBean(InfraRabbitProperties.class);
                    assertThat(context).hasSingleBean(InfraRabbitTemplate.class);
                    assertThat(context).hasSingleBean(DelayQueuePublisherPort.class);
                });
    }

    @Test
    @DisplayName("當配置 infra.rabbitmq.enabled=false 時不載入裝配")
    void testAutoConfigurationDisabled() {
        contextRunner
                .withUserConfiguration(MockRabbitConfig.class)
                .withPropertyValues("infra.rabbitmq.enabled=false")
                .run(context -> {
                    assertThat(context).doesNotHaveBean(InfraRabbitTemplate.class);
                    assertThat(context).doesNotHaveBean(DelayQueuePublisherPort.class);
                });
    }
}
