package com.blcpgt.sdk.redis.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link RedisSdkProperties} 單元測試
 *
 * @author blcpgt
 * @since 1.0.0
 */
@DisplayName("RedisSdkProperties 配置屬性預設值測試")
class RedisSdkPropertiesTest {

    /**
     * Feature: Redis SDK 外部化配置預設值完整性驗證
     * Scenario: 驗證新建 RedisSdkProperties 實例之所有預設開關與超時值
     * Given 建立預設 RedisSdkProperties
     * When 讀取各子屬性
     * Then 應符合規格書定義之預設值（10m 快取、10% jitter、30s 空值、3s 等鎖、30s Watchdog、24h 冪等）
     */
    @Test
    @DisplayName("Feature: RedisSdkProperties - Scenario: 驗證所有預設配置與子開關")
    void shouldHaveExpectedDefaults() {
        RedisSdkProperties props = new RedisSdkProperties();

        assertThat(props.isEnabled()).isTrue();
        assertThat(props.getCache().isEnabled()).isTrue();
        assertThat(props.getCache().getDefaultTtl()).isEqualTo(Duration.ofMinutes(10));
        assertThat(props.getCache().getTtlJitterPercent()).isEqualTo(10);
        assertThat(props.getCache().isCacheNullValues()).isTrue();
        assertThat(props.getCache().getNullValueTtl()).isEqualTo(Duration.ofSeconds(30));
        assertThat(props.getLock().isEnabled()).isTrue();
        assertThat(props.getLock().getDefaultWaitTime()).isEqualTo(Duration.ofSeconds(3));
        assertThat(props.getLock().getWatchdogTimeout()).isEqualTo(Duration.ofSeconds(30));
        assertThat(props.getIdempotency().isEnabled()).isTrue();
        assertThat(props.getIdempotency().getDefaultTtl()).isEqualTo(Duration.ofHours(24));
        assertThat(props.getRateLimiter().isEnabled()).isTrue();
    }
}
