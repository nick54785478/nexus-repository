package com.blcpgt.sdk.redis.infra.support;

import java.util.Objects;

/**
 * Redis 全域 Key 命名空間前綴解析器 (Infrastructure Support)
 * <p>
 * <b>【架構定位】</b><br>
 * 屬於基礎設施支撐元件 ({@code infra/support/})，非實作應用埠之 Outbound Adapter。<br>
 * 統一將所有 SDK 操作的 Redis 鍵名規範為 {@code <keyPrefix>:<category>:<rawKey>} 格式
 * （例如 {@code order-service:lock:stock:1001}），確保多微服務共用單一 Redis 實例時絕不發生鍵名碰撞，
 * 並方便維運透過 Redis Insight 按微服務與功能分類檢索。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
public class RedisKeyPrefixResolver {

    /**
     * 快取類別命名空間片段
     */
    public static final String CATEGORY_CACHE = "cache";

    /**
     * 分散式鎖類別命名空間片段
     */
    public static final String CATEGORY_LOCK = "lock";

    /**
     * 冪等鍵類別命名空間片段
     */
    public static final String CATEGORY_IDEMPOTENCY = "idem";

    /**
     * 限流器類別命名空間片段
     */
    public static final String CATEGORY_RATE_LIMIT = "ratelimit";

    /**
     * 正規化後之微服務命名空間前綴（已去除首尾空白與多餘冒號）
     */
    private final String normalizedPrefix;

    /**
     * 建立命名空間前綴解析器
     *
     * @param keyPrefix 外部配置之命名空間前綴（若為 {@code null} 或空白則不附加應用前綴，僅保留分類前綴）
     */
    public RedisKeyPrefixResolver(String keyPrefix) {
        this.normalizedPrefix = sanitizeSegment(keyPrefix);
    }

    /**
     * 組裝快取完整 Redis Key：{@code <prefix>:cache:<key>}
     *
     * @param key 業務邏輯快取鍵名
     * @return 完整 Redis Key
     */
    public String cacheKey(String key) {
        return buildKey(CATEGORY_CACHE, key);
    }

    /**
     * 組裝分散式鎖完整 Redis Key：{@code <prefix>:lock:<lockKey>}
     *
     * @param lockKey 業務邏輯鎖鍵名
     * @return 完整 Redis Key
     */
    public String lockKey(String lockKey) {
        return buildKey(CATEGORY_LOCK, lockKey);
    }

    /**
     * 組裝冪等去重完整 Redis Key：{@code <prefix>:idem:<idempotencyKey>}
     *
     * @param idempotencyKey 冪等識別鍵
     * @return 完整 Redis Key
     */
    public String idempotencyKey(String idempotencyKey) {
        return buildKey(CATEGORY_IDEMPOTENCY, idempotencyKey);
    }

    /**
     * 組裝限流器完整 Redis Key：{@code <prefix>:ratelimit:<key>}
     *
     * @param key 限流邏輯鍵名
     * @return 完整 Redis Key
     */
    public String rateLimitKey(String key) {
        return buildKey(CATEGORY_RATE_LIMIT, key);
    }

    /**
     * 取得正規化後的微服務前綴
     *
     * @return 正規化前綴（無前綴時為空字串）
     */
    public String getNormalizedPrefix() {
        return normalizedPrefix;
    }

    /**
     * 統一組裝含分類前綴之完整 Redis Key 並檢核原始鍵名非空
     *
     * @param category 功能分類名稱
     * @param rawKey   呼叫端傳入之原始邏輯鍵名
     * @return 格式化完成之 Redis Key
     */
    private String buildKey(String category, String rawKey) {
        Objects.requireNonNull(rawKey, "Redis key 不得為 null");
        String cleanedKey = sanitizeLeadingColons(rawKey.trim());
        if (cleanedKey.isEmpty()) {
            throw new IllegalArgumentException("Redis key 不得為空白");
        }
        if (normalizedPrefix.isEmpty()) {
            return category + ":" + cleanedKey;
        }
        return normalizedPrefix + ":" + category + ":" + cleanedKey;
    }

    /**
     * 清除前綴首尾空白與多餘冒號，避免拼出 {@code app::cache:k1}
     *
     * @param segment 原始前綴片段
     * @return 正規化片段
     */
    private static String sanitizeSegment(String segment) {
        if (segment == null) {
            return "";
        }
        String trimmed = segment.trim();
        int start = 0;
        int end = trimmed.length();
        while (start < end && trimmed.charAt(start) == ':') {
            start++;
        }
        while (end > start && trimmed.charAt(end - 1) == ':') {
            end--;
        }
        return trimmed.substring(start, end);
    }

    /**
     * 去除邏輯鍵名開頭多餘冒號
     *
     * @param key 原始鍵名
     * @return 去除前導冒號後的鍵名
     */
    private static String sanitizeLeadingColons(String key) {
        int start = 0;
        while (start < key.length() && key.charAt(start) == ':') {
            start++;
        }
        return key.substring(start);
    }
}
