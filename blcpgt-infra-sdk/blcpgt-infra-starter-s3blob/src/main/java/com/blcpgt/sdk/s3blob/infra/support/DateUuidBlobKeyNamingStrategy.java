package com.blcpgt.sdk.s3blob.infra.support;

import com.blcpgt.sdk.s3blob.application.port.BlobKeyNamingStrategy;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * 預設日期分層 + UUID 物件鍵命名策略 (Default {@link BlobKeyNamingStrategy})
 * <p>
 * <b>【命名格式】</b><br>
 * 輸出格式為 {@code {directory}/{yyyy}/{MM}/{dd}/{uuid32}.{ext}}（若 {@code directory} 為空則省略首段），
 * 具備以下優點：
 * <ul>
 *   <li>避免同名檔案覆蓋與非 ASCII 原始檔名編碼相容性問題。</li>
 *   <li>依日期分層提升物件瀏覽管理性與生命週期歸檔便利度。</li>
 *   <li>嚴格過濾副檔名僅保留英數字，防範路徑注入。</li>
 * </ul>
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
public class DateUuidBlobKeyNamingStrategy implements BlobKeyNamingStrategy {

    private static final DateTimeFormatter DATE_PATH_FORMATTER = DateTimeFormatter.ofPattern("yyyy/MM/dd");

    private final BlobKeySanitizer sanitizer;
    private final Clock clock;

    /**
     * 以系統 UTC 時鐘建構預設命名策略
     *
     * @param sanitizer 路徑淨化器
     */
    public DateUuidBlobKeyNamingStrategy(BlobKeySanitizer sanitizer) {
        this(sanitizer, Clock.systemUTC());
    }

    /**
     * 以指定時鐘建構預設命名策略（便於單元測試固定日期斷言）
     *
     * @param sanitizer 路徑淨化器
     * @param clock     時鐘實例
     */
    public DateUuidBlobKeyNamingStrategy(BlobKeySanitizer sanitizer, Clock clock) {
        this.sanitizer = Objects.requireNonNull(sanitizer, "sanitizer 不得為 null");
        this.clock = Objects.requireNonNull(clock, "clock 不得為 null");
    }

    /**
     * 依業務目錄與原始檔名產生日期分層 + UUID 邏輯物件鍵
     *
     * @param directory        業務分類目錄（可空）
     * @param originalFilename 原始檔名（可空，僅安全萃取副檔名）
     * @return 安全唯一之邏輯物件鍵
     */
    @Override
    public String generateKey(String directory, String originalFilename) {
        String cleanDir = sanitizer.normalizeOptionalSegment(directory);
        String datePath = LocalDate.now(clock).format(DATE_PATH_FORMATTER);
        String uuid = UUID.randomUUID().toString().replace("-", "");
        String ext = extractSafeExtension(originalFilename);
        String filename = ext.isEmpty() ? uuid : uuid + "." + ext;

        return cleanDir.isEmpty()
                ? datePath + "/" + filename
                : cleanDir + "/" + datePath + "/" + filename;
    }

    /**
     * 自原始檔名安全萃取小寫純英數字副檔名（上限 16 字元，防止雙重路徑或特殊字元注入）
     *
     * @param originalFilename 原始檔名
     * @return 安全副檔名（無合法副檔名時回傳空字串）
     */
    private String extractSafeExtension(String originalFilename) {
        if (originalFilename == null || originalFilename.isBlank()) {
            return "";
        }
        String unified = originalFilename.trim().replace('\\', '/');
        int lastSlash = unified.lastIndexOf('/');
        String baseName = (lastSlash >= 0) ? unified.substring(lastSlash + 1) : unified;
        int dotIndex = baseName.lastIndexOf('.');
        if (dotIndex <= 0 || dotIndex == baseName.length() - 1) {
            return "";
        }
        String rawExt = baseName.substring(dotIndex + 1).toLowerCase(Locale.ROOT);
        String sanitizedExt = rawExt.replaceAll("[^a-z0-9]", "");
        if (sanitizedExt.isEmpty() || sanitizedExt.length() > 16) {
            return "";
        }
        return sanitizedExt;
    }
}
