package com.infra.s3blob.presentation.resource.in;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 簽發前端直傳 PUT 預簽名網址請求載體 (純資料載體 — 遵循 AGENTS.md 3-1: V + N + Resource)
 *
 * @param directory        業務分類目錄
 * @param originalFilename 原始檔名
 * @param contentType      限制上傳 MIME 類型
 * @param expirySeconds    有效秒數（留空採預設 15 分鐘）
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Schema(description = "簽發前端直傳 PUT 預簽名網址請求參數")
public record CreatePresignedUploadResource(
        @Schema(description = "業務分類目錄", example = "direct-uploads")
        String directory,

        @Schema(description = "原始檔名", example = "avatar.png")
        String originalFilename,

        @Schema(description = "限制上傳 MIME 類型", example = "text/plain")
        String contentType,

        @Schema(description = "有效秒數（留空採預設 900 秒）", example = "600")
        Long expirySeconds
) {
}
