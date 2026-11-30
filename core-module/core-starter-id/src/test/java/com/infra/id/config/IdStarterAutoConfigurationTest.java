package com.infra.id.config;

import com.infra.common.port.id.IdGeneratorPort;
import com.infra.common.port.id.SequenceGeneratorPort;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

@DisplayName("IdStarterAutoConfiguration 自動裝配測試")
class IdStarterAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(IdStarterAutoConfiguration.class));

    @Configuration
    static class MockJpaConfig {
        @Bean
        public jakarta.persistence.EntityManagerFactory entityManagerFactory() {
            return mock(jakarta.persistence.EntityManagerFactory.class);
        }
    }

    @Test
    @DisplayName("無 JPA 環境下預設僅裝配 IdGeneratorPort (雪花)")
    void testAutoConfigurationSnowflakeOnly() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(InfraIdProperties.class);
            assertThat(context).hasSingleBean(IdGeneratorPort.class);
            assertThat(context).doesNotHaveBean(SequenceGeneratorPort.class);
        });
    }

    @Test
    @DisplayName("顯式指定 workerId 與 datacenterId 裝配 IdGeneratorPort")
    void testAutoConfigurationExplicitSnowflake() {
        contextRunner
                .withPropertyValues(
                        "infra.id.snowflake.worker-id=2",
                        "infra.id.snowflake.datacenter-id=3"
                )
                .run(context -> {
                    assertThat(context).hasSingleBean(IdGeneratorPort.class);
                });
    }

    @Test
    @DisplayName("存在 EntityManager 時同時裝配 SequenceGeneratorPort")
    void testAutoConfigurationWithSequence() {
        contextRunner
                .withUserConfiguration(MockJpaConfig.class)
                .run(context -> {
                    assertThat(context).hasSingleBean(IdGeneratorPort.class);
                    assertThat(context).hasSingleBean(SequenceGeneratorPort.class);
                });
    }

    @Test
    @DisplayName("配置 infra.id.sequence.enabled=false 時不裝配 SequenceGeneratorPort")
    void testAutoConfigurationSequenceDisabled() {
        contextRunner
                .withUserConfiguration(MockJpaConfig.class)
                .withPropertyValues("infra.id.sequence.enabled=false")
                .run(context -> {
                    assertThat(context).hasSingleBean(IdGeneratorPort.class);
                    assertThat(context).doesNotHaveBean(SequenceGeneratorPort.class);
                });
    }
}
