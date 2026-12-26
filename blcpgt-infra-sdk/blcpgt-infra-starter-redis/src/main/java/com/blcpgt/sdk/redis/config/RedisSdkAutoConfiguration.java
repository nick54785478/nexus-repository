package com.blcpgt.sdk.redis.config;

import com.blcpgt.sdk.redis.application.port.CacheOperator;
import com.blcpgt.sdk.redis.application.port.DistributedLockOperator;
import com.blcpgt.sdk.redis.application.port.IdempotencyStore;
import com.blcpgt.sdk.redis.application.port.RateLimiter;
import com.blcpgt.sdk.redis.infra.adapter.RedisCacheOperatorImpl;
import com.blcpgt.sdk.redis.infra.adapter.RedisIdempotencyStoreImpl;
import com.blcpgt.sdk.redis.infra.support.RedisKeyPrefixResolver;
import com.blcpgt.sdk.redis.infra.adapter.RedissonDistributedLockOperatorImpl;
import com.blcpgt.sdk.redis.infra.adapter.RedissonRateLimiterImpl;
import org.redisson.api.RedissonClient;
import org.redisson.spring.starter.RedissonAutoConfigurationCustomizer;
import org.redisson.spring.starter.RedissonAutoConfigurationV4;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;

/**
 * Redis SDK 自動裝配入口類別 (路線 B：Redisson 4.x + {@code StringRedisTemplate} + Jackson 3)
 * <p>
 * <b>【自動裝配能力】</b>
 * <ul>
 *   <li>{@link RedisKeyPrefixResolver}：全域 Key 命名空間隔離（優先 {@code blcpgt.redis.key-prefix}，次之 {@code spring.application.name}）。</li>
 *   <li>{@link DistributedLockOperator}：基於 Redisson {@code RLock}（內建 Watchdog 自動續期與公平鎖）。</li>
 *   <li>{@link RateLimiter}：基於 Redisson {@code RRateLimiter} 令牌桶限流。</li>
 *   <li>{@link CacheOperator}：基於 {@code StringRedisTemplate} + 單例 Jackson 3 {@code ObjectMapper}（防雪崩／防穿透／防擊穿）。</li>
 *   <li>{@link IdempotencyStore}：基於 {@code StringRedisTemplate} 原子 {@code SET NX EX} 冪等防重。</li>
 * </ul>
 * 所有對外 Port 皆標註 {@link ConditionalOnMissingBean} 並具備獨立子開關，下游微服務可自由覆蓋或按需停用。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
@AutoConfiguration(after = {
        RedissonAutoConfigurationV4.class,
        DataRedisAutoConfiguration.class,
        JacksonAutoConfiguration.class
})
@ConditionalOnProperty(prefix = "blcpgt.redis", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(RedisSdkProperties.class)
public class RedisSdkAutoConfiguration {

    /**
     * 註冊全域 Key 命名空間前綴解析器（未顯式設定 {@code blcpgt.redis.key-prefix} 時自動採用 {@code spring.application.name}）
     *
     * @param properties  Redis SDK 配置屬性
     * @param environment Spring 環境物件
     * @return {@link RedisKeyPrefixResolver}
     */
    @Bean
    @ConditionalOnMissingBean(RedisKeyPrefixResolver.class)
    public RedisKeyPrefixResolver redisKeyPrefixResolver(RedisSdkProperties properties, Environment environment) {
        String configuredPrefix = properties.getKeyPrefix();
        String effectivePrefix = (configuredPrefix != null && !configuredPrefix.isBlank())
                ? configuredPrefix
                : environment.getProperty("spring.application.name", "app");
        return new RedisKeyPrefixResolver(effectivePrefix);
    }

    /**
     * Redisson 4.x 能力自動裝配分支（分散式鎖 Watchdog 與令牌桶限流器）
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(RedissonClient.class)
    static class RedissonCapabilitiesConfiguration {

        /**
         * 將 {@code blcpgt.redis.lock.watchdog-timeout} 套用至 Redisson 全局 Watchdog 超時設定
         *
         * @param properties Redis SDK 配置屬性
         * @return {@link RedissonAutoConfigurationCustomizer}
         */
        @Bean
        @ConditionalOnMissingBean(name = "blcpgtRedissonWatchdogCustomizer")
        @ConditionalOnProperty(prefix = "blcpgt.redis.lock", name = "enabled", havingValue = "true", matchIfMissing = true)
        public RedissonAutoConfigurationCustomizer blcpgtRedissonWatchdogCustomizer(RedisSdkProperties properties) {
            return config -> {
                Duration watchdogTimeout = properties.getLock().getWatchdogTimeout();
                if (watchdogTimeout != null && !watchdogTimeout.isZero() && !watchdogTimeout.isNegative()) {
                    config.setLockWatchdogTimeout(watchdogTimeout.toMillis());
                }
            };
        }

        /**
         * 註冊預設的 Redisson 分散式互斥鎖操作器 ({@link DistributedLockOperator})
         *
         * @param redissonClient    Redisson 用戶端
         * @param keyPrefixResolver 命名空間前綴解析器
         * @param properties        Redis SDK 配置屬性
         * @return {@link RedissonDistributedLockOperatorImpl}
         */
        @Bean
        @ConditionalOnBean(RedissonClient.class)
        @ConditionalOnMissingBean(DistributedLockOperator.class)
        @ConditionalOnProperty(prefix = "blcpgt.redis.lock", name = "enabled", havingValue = "true", matchIfMissing = true)
        public DistributedLockOperator distributedLockOperator(
                RedissonClient redissonClient,
                RedisKeyPrefixResolver keyPrefixResolver,
                RedisSdkProperties properties) {
            return new RedissonDistributedLockOperatorImpl(redissonClient, keyPrefixResolver, properties);
        }

        /**
         * 註冊預設的 Redisson 分散式令牌桶限流器 ({@link RateLimiter})
         *
         * @param redissonClient    Redisson 用戶端
         * @param keyPrefixResolver 命名空間前綴解析器
         * @return {@link RedissonRateLimiterImpl}
         */
        @Bean
        @ConditionalOnBean(RedissonClient.class)
        @ConditionalOnMissingBean(RateLimiter.class)
        @ConditionalOnProperty(prefix = "blcpgt.redis.rate-limiter", name = "enabled", havingValue = "true", matchIfMissing = true)
        public RateLimiter rateLimiter(
                RedissonClient redissonClient,
                RedisKeyPrefixResolver keyPrefixResolver) {
            return new RedissonRateLimiterImpl(redissonClient, keyPrefixResolver);
        }
    }

    /**
     * Spring Data Redis 純字串 + Jackson 3 能力自動裝配分支（純 JSON 快取與冪等去重）
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(StringRedisTemplate.class)
    static class StringRedisCapabilitiesConfiguration {

        /**
         * 註冊預設的純 JSON 快取操作器 ({@link CacheOperator})
         *
         * @param stringRedisTemplate             純字串 Redis 模板
         * @param objectMapperProvider            容器單例 Jackson 3 {@link ObjectMapper} 提供者
         * @param keyPrefixResolver               命名空間前綴解析器
         * @param properties                      Redis SDK 配置屬性
         * @param distributedLockOperatorProvider 可選分散式鎖操作器提供者（供單飛防擊穿使用）
         * @return {@link RedisCacheOperatorImpl}
         */
        @Bean
        @ConditionalOnBean(StringRedisTemplate.class)
        @ConditionalOnMissingBean(CacheOperator.class)
        @ConditionalOnProperty(prefix = "blcpgt.redis.cache", name = "enabled", havingValue = "true", matchIfMissing = true)
        public CacheOperator cacheOperator(
                StringRedisTemplate stringRedisTemplate,
                ObjectProvider<ObjectMapper> objectMapperProvider,
                RedisKeyPrefixResolver keyPrefixResolver,
                RedisSdkProperties properties,
                ObjectProvider<DistributedLockOperator> distributedLockOperatorProvider) {
            ObjectMapper objectMapper = objectMapperProvider.getIfAvailable(() -> JsonMapper.builder().build());
            return new RedisCacheOperatorImpl(
                    stringRedisTemplate,
                    objectMapper,
                    keyPrefixResolver,
                    properties,
                    distributedLockOperatorProvider
            );
        }

        /**
         * 註冊預設的 Redis 冪等去重儲存 ({@link IdempotencyStore})
         *
         * @param stringRedisTemplate 純字串 Redis 模板
         * @param keyPrefixResolver   命名空間前綴解析器
         * @param properties          Redis SDK 配置屬性
         * @return {@link RedisIdempotencyStoreImpl}
         */
        @Bean
        @ConditionalOnBean(StringRedisTemplate.class)
        @ConditionalOnMissingBean(IdempotencyStore.class)
        @ConditionalOnProperty(prefix = "blcpgt.redis.idempotency", name = "enabled", havingValue = "true", matchIfMissing = true)
        public IdempotencyStore idempotencyStore(
                StringRedisTemplate stringRedisTemplate,
                RedisKeyPrefixResolver keyPrefixResolver,
                RedisSdkProperties properties) {
            return new RedisIdempotencyStoreImpl(stringRedisTemplate, keyPrefixResolver, properties);
        }
    }
}
