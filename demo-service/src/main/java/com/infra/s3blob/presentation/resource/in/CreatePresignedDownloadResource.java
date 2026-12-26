package com.infra.s3blob.presentation.resource.in;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 簽發預簽名下載網址請求載體 (純資料載體 — 遵循 AGENTS.md 3-1: V + N + Resource)
 *
 * @param objectKey        目標物件鍵名
 * @param expirySeconds    有效秒數（留空採預設 15 分鐘）
 * @param downloadFilename 瀏覽器另存檔名（選填，支援中文 RFC 5987 編碼）
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Schema(description = "簽發短期預簽名下載網址請求參數")
public record CreatePresignedDownloadResource(
        @Schema(description = "目標物件鍵名", example = "notes/2026/12/27/sample.txt")
        String objectKey,

        @Schema(description = "有效秒數（留空採預設 900 秒）", example = "600")
        Long expirySeconds,

        @Schema(description = "瀏覽器另存檔名（選填）", example = "2026對帳單.txt")
        String downloadFilename
) {
}
