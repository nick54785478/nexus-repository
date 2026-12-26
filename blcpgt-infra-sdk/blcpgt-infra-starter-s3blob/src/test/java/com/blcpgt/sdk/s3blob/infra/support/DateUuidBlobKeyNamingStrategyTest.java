package com.blcpgt.sdk.s3blob.infra.support;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link DateUuidBlobKeyNamingStrategy} 單元測試
 *
 * @author blcpgt
 * @since 1.0.0
 */
@DisplayName("DateUuidBlobKeyNamingStrategy (日期分層 + UUID 命名策略) 單元測試")
class DateUuidBlobKeyNamingStrategyTest {

    private final Clock fixedClock = Clock.fixed(Instant.parse("2026-12-27T02:30:00Z"), ZoneOffset.UTC);
    private final DateUuidBlobKeyNamingStrategy strategy =
            new DateUuidBlobKeyNamingStrategy(new BlobKeySanitizer(""), fixedClock);

    /**
     * Feature: 日期分層 + UUID 安全物件鍵生成
     * Scenario: 依業務目錄與原始中文檔名產生標準日期分層路徑並保留小寫副檔名
     * Given 固定日期 2026-12-27
     * When 呼叫 generateKey("invoices", "2026年度報表.PDF")
     * Then 回傳物件鍵應符合 "invoices/2026/12/27/{32位元hex}.pdf"
     */
    @Test
    @DisplayName("Feature: 物件命名策略 - Scenario: 產出日期分層與 UUID 鍵名並保留安全小寫副檔名")
    void shouldGenerateDatePartitionedUuidKeyWithSafeExtension() {
        String key = strategy.generateKey("invoices", "2026年度報表.PDF");

        assertThat(key).matches("^invoices/2026/12/27/[0-9a-f]{32}\\.pdf$");
    }

    /**
     * Feature: 無目錄與無副檔名安全退避
     * Scenario: 當目錄為空或原始檔名無副檔名／含路徑前綴時，仍正確生成安全鍵名
     * Given 固定日期 2026-12-27
     * When 呼叫 generateKey("", "README") 與 generateKey("avatars", "C:\\fakepath\\pic.PNG")
     * Then 不應出現多餘斜線或偽造路徑，並正確萃取出副檔名
     */
    @Test
    @DisplayName("Feature: 物件命名策略 - Scenario: 處理空目錄、無副檔名與含路徑之檔名")
    void shouldHandleEmptyDirectoryAndNoExtensionSafely() {
        String noDirKey = strategy.generateKey("", "README");
        String fakePathKey = strategy.generateKey("avatars", "C:\\fakepath\\pic.PNG");

        assertThat(noDirKey).matches("^2026/12/27/[0-9a-f]{32}$");
        assertThat(fakePathKey).matches("^avatars/2026/12/27/[0-9a-f]{32}\\.png$");
    }
}
