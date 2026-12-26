package com.infra.s3blob.application.contract;

/**
 * 簽發前端直傳預簽名網址命令 (Command — 遵循 AGENTS.md 3-4: V + N + Command)
 *
 * @param directory        業務目錄分類
 * @param originalFilename 原始檔名（供產生安全鍵名）
 * @param contentType      限制上傳 MIME 類型
 * @param expirySeconds    有效秒數（留空採預設配置）
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record GeneratePresignedUploadCommand(
        String directory,
        String originalFilename,
        String contentType,
        Long expirySeconds
) {
}
