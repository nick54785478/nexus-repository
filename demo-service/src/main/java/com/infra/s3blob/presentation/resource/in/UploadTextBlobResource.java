package com.infra.s3blob.presentation.resource.in;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Map;

/**
 * 上傳純文字／JSON 檔案請求載體 (純資料載體 — 遵循 AGENTS.md 3-1: V + N + Resource)
 *
 * @param directory    業務分類目錄
 * @param filename     原始檔名
 * @param content      文字內容
 * @param contentType  MIME 類型（選填）
 * @param userMetadata 自訂中繼資料（選填）
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Schema(description = "上傳純文字／JSON 檔案請求參數")
public record UploadTextBlobResource(
        @Schema(description = "業務分類目錄", example = "notes")
        String directory,

        @Schema(description = "原始檔名（供自動萃取安全副檔名）", example = "order-summary.txt")
        String filename,

        @Schema(description = "UTF-8 文字內容", example = "Hello S3Blob SDK! 跨中間件測試內容")
        String content,

        @Schema(description = "MIME 類型（留空採 text/plain; charset=utf-8）", example = "text/plain; charset=utf-8")
        String contentType,

        @Schema(description = "自訂物件中繼資料（選填）", example = "{\"biz-id\":\"ORD-001\"}")
        Map<String, String> userMetadata
) {
}
