package com.infra.redis.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Redis Sample 獨立展示模組配置類別 (Configuration Layer)
 * <p>
 * <b>【架構定位】</b><br>
 * 遵循 AGENTS.md 規範：配置類統一收斂於模組 {@code config/} 套件內，負責：
 * <ul>
 *   <li>啟用 {@link RedisSampleProperties} 外部化參數綁定。</li>
 *   <li>集中宣告本展示模組的 Redis 邏輯鍵命名空間常數（由 SDK 自動再補上 {@code <key-prefix>:<category>:}）。</li>
 *   <li>註冊高併發模擬專用之 JDK 21 虛擬執行緒執行器（{@code redisSampleConcurrencyExecutor}），
 *       並由 Spring 容器於關閉時自動執行 {@code close} 優雅回收。</li>
 * </ul>
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Configuration
@EnableConfigurationProperties(RedisSampleProperties.class)
public class RedisSampleConfig {

    /**
     * 分散式鎖獨立展示邏輯鍵前綴
     */
    public static final String LOCK_DEMO_PREFIX = "sample:lock:";

    /**
     * 高併發秒殺扣庫存鎖鍵前綴
     */
    public static final String FLASH_SALE_LOCK_PREFIX = "sample:flash-sale:lock:";

    /**
     * 高併發秒殺商品庫存快取鍵前綴
     */
    public static final String FLASH_SALE_STOCK_PREFIX = "sample:flash-sale:stock:";

    /**
     * 令牌桶限流邏輯鍵前綴
     */
    public static final String RATE_LIMIT_PREFIX = "sample:ratelimit:";

    /**
     * 冪等防重邏輯鍵前綴
     */
    public static final String IDEMPOTENCY_PREFIX = "sample:idem:";

    /**
     * 熱點商品防擊穿快取鍵前綴
     */
    public static final String HOT_ITEM_CACHE_PREFIX = "sample:hot-item:";

    /**
     * 註冊高併發秒殺模擬專用之虛擬執行緒池（JDK 21 Virtual Threads，輕量支撐百級併發搶鎖模擬）
     *
     * @return 專用於 Redis 高併發展示的 {@link ExecutorService}
     */
    @Bean(name = "redisSampleConcurrencyExecutor", destroyMethod = "close")
    public ExecutorService redisSampleConcurrencyExecutor() {
        return Executors.newVirtualThreadPerTaskExecutor();
    }
}
