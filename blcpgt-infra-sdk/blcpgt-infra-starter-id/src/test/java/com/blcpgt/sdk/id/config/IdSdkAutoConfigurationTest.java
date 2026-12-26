package com.blcpgt.sdk.id.config;

import com.blcpgt.sdk.id.application.port.IdGenerator;
import com.blcpgt.sdk.id.application.port.SequenceGenerator;
import com.blcpgt.sdk.id.infra.adapter.SnowflakeIdGenerator;
import jakarta.persistence.EntityManagerFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

@DisplayName("IdSdkAutoConfiguration 自動裝配測試")
class IdSdkAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(IdSdkAutoConfiguration.class));

    @Configuration
    static class MockJpaConfig {
        @Bean
        public EntityManagerFactory entityManagerFactory() {
            return mock(EntityManagerFactory.class);
        }
    }

    @Test
    @DisplayName("無資料庫環境時，仍可獨立裝配 SnowflakeIdGenerator，不裝配 SequenceGenerator")
    void shouldAutoConfigureSnowflakeOnlyWithoutJpa() {
        contextRunner
                .withPropertyValues("blcpgt.id.snowflake.worker-id=5", "blcpgt.id.snowflake.datacenter-id=6")
                .run(context -> {
                    assertThat(context).hasSingleBean(IdGenerator.class);
                    assertThat(context).doesNotHaveBean(SequenceGenerator.class);
                    SnowflakeIdGenerator generator = (SnowflakeIdGenerator) context.getBean(IdGenerator.class);
                    assertThat(generator.getWorkerId()).isEqualTo(5L);
                    assertThat(generator.getDatacenterId()).isEqualTo(6L);
                    assertThat(generator.nextCode("ORD")).startsWith("ORD");
                });
    }

    @Test
    @DisplayName("存在 EntityManagerFactory 時，同時裝配 IdGenerator 與 SequenceGenerator")
    void shouldAutoConfigureBothWithJpa() {
        contextRunner
                .withUserConfiguration(MockJpaConfig.class)
                .run(context -> {
                    assertThat(context).hasSingleBean(IdGenerator.class);
                    assertThat(context).hasSingleBean(SequenceGenerator.class);
                });
    }

    @Test
    @DisplayName("當 blcpgt.id.sequence.enabled=false 時不裝配 SequenceGenerator")
    void shouldDisableSequenceWhenPropertyFalse() {
        contextRunner
                .withUserConfiguration(MockJpaConfig.class)
                .withPropertyValues("blcpgt.id.sequence.enabled=false")
                .run(context -> {
                    assertThat(context).hasSingleBean(IdGenerator.class);
                    assertThat(context).doesNotHaveBean(SequenceGenerator.class);
                });
    }
}
