package com.infra.s3blob.application.contract;

/**
 * 簽發預簽名下載網址命令 (Command — 遵循 AGENTS.md 3-4: V + N + Command)
 *
 * @param objectKey        目標物件鍵名
 * @param expirySeconds    有效秒數（留空採預設配置）
 * @param downloadFilename 瀏覽器另存檔名（選填）
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record GeneratePresignedDownloadCommand(
        String objectKey,
        Long expirySeconds,
        String downloadFilename
) {
}
