package com.blcpgt.sdk.redis.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Redis SDK 外部化配置屬性 ({@code blcpgt.redis.*})
 * <p>
 * Redis 伺服器連線資訊（Host、Port、Password、Cluster/Sentinel）一律由下游微服務於 {@code spring.data.redis.*} 自行配置；
 * 本屬性類專注控管命名空間前綴、快取防雪崩／防穿透策略、分散式鎖超時、冪等預設保留與各子能力開關。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
@Data
@ConfigurationProperties(prefix = "blcpgt.redis")
public class RedisSdkProperties {

    /**
     * Redis SDK 自動裝配總開關 (預設: true)
     */
    private boolean enabled = true;

    /**
     * 全域 Key 命名空間前綴（若留空則於自動裝配時退避讀取 {@code spring.application.name}，最終退避為 {@code app}）
     */
    private String keyPrefix;

    /**
     * 快取操作器細部配置 ({@code blcpgt.redis.cache.*})
     */
    private Cache cache = new Cache();

    /**
     * 分散式互斥鎖細部配置 ({@code blcpgt.redis.lock.*})
     */
    private Lock lock = new Lock();

    /**
     * 冪等去重細部配置 ({@code blcpgt.redis.idempotency.*})
     */
    private Idempotency idempotency = new Idempotency();

    /**
     * 分散式限流器細部配置 ({@code blcpgt.redis.rate-limiter.*})
     */
    private RateLimiter rateLimiter = new RateLimiter();

    /**
     * 快取策略屬性
     */
    @Data
    public static class Cache {

        /**
         * 是否啟用 {@code CacheOperator} 自動裝配 (預設: true)
         */
        private boolean enabled = true;

        /**
         * 未指定 TTL 時之預設快取過期時間 (預設: 10 分鐘)
         */
        private Duration defaultTtl = Duration.ofMinutes(10);

        /**
         * 隨機 TTL 抖動百分比 (0 ~ 50，預設: 10，表示於原 TTL 基礎上隨機增加 0% ~ +10% 以防快取雪崩；0 代表停用)
         */
        private int ttlJitterPercent = 10;

        /**
         * 是否於 {@code getOrLoad} 查無資料（回傳 {@code null}）時寫入短時效空值佔位以防快取穿透 (預設: true)
         */
        private boolean cacheNullValues = true;

        /**
         * 空值佔位快取存活時間 (預設: 30 秒)
         */
        private Duration nullValueTtl = Duration.ofSeconds(30);
    }

    /**
     * 分散式鎖策略屬性
     */
    @Data
    public static class Lock {

        /**
         * 是否啟用 {@code DistributedLockOperator} 自動裝配 (預設: true)
         */
        private boolean enabled = true;

        /**
         * 呼叫端未指定等待時間時之預設最長搶鎖等待時間 (預設: 3 秒)
         */
        private Duration defaultWaitTime = Duration.ofSeconds(3);

        /**
         * Redisson Watchdog 預設鎖超時時間 (預設: 30 秒；Redisson 將於每 1/3 週期自動續期)
         */
        private Duration watchdogTimeout = Duration.ofSeconds(30);
    }

    /**
     * 冪等去重策略屬性
     */
    @Data
    public static class Idempotency {

        /**
         * 是否啟用 {@code IdempotencyStore} 自動裝配 (預設: true)
         */
        private boolean enabled = true;

        /**
         * 未指定 TTL 時之預設冪等鍵保留時間 (預設: 24 小時)
         */
        private Duration defaultTtl = Duration.ofHours(24);
    }

    /**
     * 分散式限流器屬性
     */
    @Data
    public static class RateLimiter {

        /**
         * 是否啟用 {@code RateLimiter} 自動裝配 (預設: true)
         */
        private boolean enabled = true;
    }
}
