package com.blcpgt.sdk.redis.config;

import com.blcpgt.sdk.redis.application.port.CacheOperator;
import com.blcpgt.sdk.redis.application.port.DistributedLockOperator;
import com.blcpgt.sdk.redis.application.port.IdempotencyStore;
import com.blcpgt.sdk.redis.application.port.RateLimiter;
import com.blcpgt.sdk.redis.infra.support.RedisKeyPrefixResolver;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.redisson.spring.starter.RedissonAutoConfigurationCustomizer;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * {@link RedisSdkAutoConfiguration} 自動裝配測試
 *
 * @author blcpgt
 * @since 1.0.0
 */
@DisplayName("RedisSdkAutoConfiguration 自動裝配測試 (4 大 Port + Watchdog + 子開關)")
class RedisSdkAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(RedisSdkAutoConfiguration.class))
            .withUserConfiguration(MockRedisClientsConfig.class);

    @Configuration
    static class MockRedisClientsConfig {
        @Bean
        public RedissonClient redissonClient() {
            return mock(RedissonClient.class);
        }

        @Bean
        public StringRedisTemplate stringRedisTemplate() {
            return mock(StringRedisTemplate.class);
        }
    }

    /**
     * Feature: Redis SDK 預設全量自動裝配
     * Scenario: 同時存在 RedissonClient 與 StringRedisTemplate 時自動裝配全部 4 大 Port 與前綴解析器
     * Given spring.application.name=payment-service 且 blcpgt.redis.lock.watchdog-timeout=45s
     * When 啟動容器
     * Then 應裝配全部 4 個 Port、前綴為 "payment-service"，且 Watchdog Customizer 正確套用 45000ms
     */
    @Test
    @DisplayName("Feature: Redis 自動裝配 - Scenario: 預設同時裝配 4 大 Port、應用名前綴與 Watchdog Customizer")
    void shouldAutoConfigureAllFourPortsAndWatchdogCustomizer() {
        contextRunner
                .withPropertyValues(
                        "spring.application.name=payment-service",
                        "blcpgt.redis.lock.watchdog-timeout=45s"
                )
                .run(context -> {
                    assertThat(context).hasSingleBean(DistributedLockOperator.class);
                    assertThat(context).hasSingleBean(RateLimiter.class);
                    assertThat(context).hasSingleBean(CacheOperator.class);
                    assertThat(context).hasSingleBean(IdempotencyStore.class);
                    assertThat(context.getBean(RedisKeyPrefixResolver.class).getNormalizedPrefix())
                            .isEqualTo("payment-service");

                    RedissonAutoConfigurationCustomizer customizer =
                            context.getBean("blcpgtRedissonWatchdogCustomizer", RedissonAutoConfigurationCustomizer.class);
                    Config redissonConfig = new Config();
                    customizer.customize(redissonConfig);
                    assertThat(redissonConfig.getLockWatchdogTimeout()).isEqualTo(45000L);
                });
    }

    /**
     * Feature: 各子功能獨立開關控制
     * Scenario: 停用 rate-limiter 與 idempotency 時僅裝配 lock 與 cache
     * Given blcpgt.redis.rate-limiter.enabled=false 且 blcpgt.redis.idempotency.enabled=false
     * When 啟動容器
     * Then 應僅裝配 DistributedLockOperator 與 CacheOperator，不裝配 RateLimiter 與 IdempotencyStore
     */
    @Test
    @DisplayName("Feature: Redis 自動裝配 - Scenario: 支援各子功能開關獨立停用")
    void shouldRespectSubFeatureToggles() {
        contextRunner
                .withPropertyValues(
                        "blcpgt.redis.key-prefix=custom-app",
                        "blcpgt.redis.rate-limiter.enabled=false",
                        "blcpgt.redis.idempotency.enabled=false"
                )
                .run(context -> {
                    assertThat(context.getBean(RedisKeyPrefixResolver.class).getNormalizedPrefix())
                            .isEqualTo("custom-app");
                    assertThat(context).hasSingleBean(DistributedLockOperator.class);
                    assertThat(context).hasSingleBean(CacheOperator.class);
                    assertThat(context).doesNotHaveBean(RateLimiter.class);
                    assertThat(context).doesNotHaveBean(IdempotencyStore.class);
                });
    }

    /**
     * Feature: Redis SDK 總開關停用
     * Scenario: 設定 blcpgt.redis.enabled=false 時不裝配任何 Redis SDK Bean
     * Given blcpgt.redis.enabled=false
     * When 啟動容器
     * Then 容器內不應註冊任何 Redis SDK Port 或前綴解析器
     */
    @Test
    @DisplayName("Feature: Redis 自動裝配 - Scenario: 總開關關閉時不裝配任何 Bean")
    void shouldNotAutoConfigureWhenDisabled() {
        contextRunner
                .withPropertyValues("blcpgt.redis.enabled=false")
                .run(context -> {
                    assertThat(context).doesNotHaveBean(RedisKeyPrefixResolver.class);
                    assertThat(context).doesNotHaveBean(DistributedLockOperator.class);
                    assertThat(context).doesNotHaveBean(CacheOperator.class);
                    assertThat(context).doesNotHaveBean(IdempotencyStore.class);
                    assertThat(context).doesNotHaveBean(RateLimiter.class);
                });
    }
}
