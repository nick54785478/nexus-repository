package com.infra.redis.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Redis Sample 展示模組外部化參數配置 ({@code redis.sample.*})
 * <p>
 * <b>【架構定位】</b><br>
 * 集中管理 Redis 展示範例（分散式鎖、高併發秒殺壓測、限流、冪等與熱點快取）之預設參數與保護上限，
 * 避免將數值硬編碼散落於應用服務或控制器中。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Data
@ConfigurationProperties(prefix = "redis.sample")
public class RedisSampleProperties {

    /**
     * 分散式鎖預設最長等待秒數（預設: 3 秒）
     */
    private long defaultLockWaitSeconds = 3L;

    /**
     * 高併發秒殺模擬之預設初始庫存（預設: 10）
     */
    private int defaultFlashSaleStock = 10;

    /**
     * 高併發模擬單次請求允許的最大併發執行緒數上限（預設: 10000，支援 10,000 搶 10 電商秒殺實測）
     */
    private int maxConcurrentRequests = 10000;

    /**
     * 令牌桶限流預設視窗內最大允許次數（預設: 3）
     */
    private long defaultRateLimitPermits = 3L;

    /**
     * 令牌桶限流預設統計時間視窗秒數（預設: 10 秒）
     */
    private long defaultRateLimitWindowSeconds = 10L;

    /**
     * 冪等防重範例預設鍵保留秒數（預設: 60 秒）
     */
    private long defaultIdempotencyTtlSeconds = 60L;

    /**
     * 熱點商品快取防擊穿預設存活秒數（預設: 60 秒）
     */
    private long hotItemCacheTtlSeconds = 60L;
}
