package com.blcpgt.sdk.s3blob.infra.support;

import com.blcpgt.sdk.s3blob.application.exception.BlobValidationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link BlobKeySanitizer} 單元測試
 *
 * @author blcpgt
 * @since 1.0.0
 */
@DisplayName("BlobKeySanitizer (路徑防穿越與命名空間前綴解析) 單元測試")
class BlobKeySanitizerTest {

    /**
     * Feature: 物件鍵正規化與命名空間前綴隔離
     * Scenario: 正確拼接 keyPrefix、正規化重複與反斜線，且不重複拼接既有前綴
     * Given keyPrefix=" /order-service/ "
     * When 依序解析 "/invoices//2026\\a.pdf" 與已帶前綴的 "order-service/invoices/a.pdf"
     * Then 皆應輸出 "order-service/invoices/..." 且列舉空前綴應回傳 "order-service/"
     */
    @Test
    @DisplayName("Feature: 物件鍵淨化 - Scenario: 正規化斜線並避免重複拼接命名空間前綴")
    void shouldNormalizeSlashesAndApplyPrefixWithoutDuplication() {
        BlobKeySanitizer sanitizer = new BlobKeySanitizer(" /order-service/ ");

        assertThat(sanitizer.getNormalizedPrefix()).isEqualTo("order-service");
        assertThat(sanitizer.resolveFullKey("/invoices//2026\\a.pdf"))
                .isEqualTo("order-service/invoices/2026/a.pdf");
        assertThat(sanitizer.resolveFullKey("order-service/invoices/a.pdf"))
                .isEqualTo("order-service/invoices/a.pdf");
        assertThat(sanitizer.resolveListPrefix("")).isEqualTo("order-service/");
        assertThat(sanitizer.resolveListPrefix("invoices")).isEqualTo("order-service/invoices");
    }

    /**
     * Feature: 路徑穿越與空值安全攔截
     * Scenario: 當物件鍵包含 ../、./、NUL 字元或為空字串時立即拒絕
     * Given BlobKeySanitizer 實例
     * When 傳入 "../secret.txt"、"a/../b.txt"、"a\0b.txt" 或空白字串
     * Then 應一律拋出 BlobValidationException (400)
     */
    @Test
    @DisplayName("Feature: 物件鍵淨化 - Scenario: 阻擋路徑穿越 (../) 與非法控制字元")
    void shouldRejectPathTraversalAndBlankKeys() {
        BlobKeySanitizer sanitizer = new BlobKeySanitizer("demo-service");

        assertThatThrownBy(() -> sanitizer.resolveFullKey("../etc/passwd"))
                .isInstanceOf(BlobValidationException.class);
        assertThatThrownBy(() -> sanitizer.resolveFullKey("invoices/../secret.pdf"))
                .isInstanceOf(BlobValidationException.class);
        assertThatThrownBy(() -> sanitizer.resolveFullKey("invoices/./a.pdf"))
                .isInstanceOf(BlobValidationException.class);
        assertThatThrownBy(() -> sanitizer.resolveFullKey("invoices/a\0.pdf"))
                .isInstanceOf(BlobValidationException.class);
        assertThatThrownBy(() -> sanitizer.resolveFullKey("   "))
                .isInstanceOf(BlobValidationException.class);
    }
}
