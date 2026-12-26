package com.blcpgt.sdk.redis.infra.support;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * {@link RedisKeyPrefixResolver} 單元測試
 *
 * @author blcpgt
 * @since 1.0.0
 */
@DisplayName("RedisKeyPrefixResolver 命名空間前綴解析單元測試")
class RedisKeyPrefixResolverTest {

    /**
     * Feature: Redis Key 命名空間前綴正規化與分類拼裝
     * Scenario: 傳入含首尾空白與多餘冒號之前綴時自動清洗，並正確拼裝 4 類前綴
     * Given keyPrefix = " :order-service:: "
     * When 呼叫 cacheKey / lockKey / idempotencyKey / rateLimitKey
     * Then 應分別產出標準單冒號分隔之完整 Redis Key
     */
    @Test
    @DisplayName("Feature: 命名空間前綴 - Scenario: 自動正規化多餘冒號並產出四大分類標準鍵名")
    void shouldNormalizePrefixAndBuildCategoryKeys() {
        RedisKeyPrefixResolver resolver = new RedisKeyPrefixResolver(" :order-service:: ");

        assertThat(resolver.getNormalizedPrefix()).isEqualTo("order-service");
        assertThat(resolver.cacheKey(":product:1001")).isEqualTo("order-service:cache:product:1001");
        assertThat(resolver.lockKey("stock:1001")).isEqualTo("order-service:lock:stock:1001");
        assertThat(resolver.idempotencyKey("evt-001")).isEqualTo("order-service:idem:evt-001");
        assertThat(resolver.rateLimitKey("sms:0912")).isEqualTo("order-service:ratelimit:sms:0912");
    }

    /**
     * Feature: 無應用前綴與非法鍵名快速失敗防護
     * Scenario: 前綴為空時僅保留分類前綴，傳入 null 或空白鍵名時拋出例外
     * Given keyPrefix = ""
     * When 傳入合法鍵與非法空白鍵
     * Then 合法鍵應產出 "cache:k1"；null 拋 NullPointerException，空白拋 IllegalArgumentException
     */
    @Test
    @DisplayName("Feature: 命名空間前綴 - Scenario: 無應用前綴時保留分類前綴，非法鍵名快速失敗")
    void shouldHandleBlankPrefixAndRejectInvalidKeys() {
        RedisKeyPrefixResolver resolver = new RedisKeyPrefixResolver("   ");

        assertThat(resolver.cacheKey("k1")).isEqualTo("cache:k1");
        assertThrows(NullPointerException.class, () -> resolver.cacheKey(null));
        assertThrows(IllegalArgumentException.class, () -> resolver.lockKey("   "));
        assertThrows(IllegalArgumentException.class, () -> resolver.lockKey(":::"));
    }
}
