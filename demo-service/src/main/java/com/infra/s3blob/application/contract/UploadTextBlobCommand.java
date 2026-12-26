package com.infra.s3blob.application.contract;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 上傳純文字／JSON 物件命令 (Command — 遵循 AGENTS.md 3-4: V + N + Command)
 *
 * @param directory    業務目錄分類（例如 {@code "notes"}、{@code "invoices"}）
 * @param filename     原始檔名（例如 {@code "hello.txt"}）
 * @param content      文字內容（以 UTF-8 編碼上傳）
 * @param contentType  MIME 類型（留空採 {@code text/plain; charset=utf-8}）
 * @param userMetadata 自訂中繼資料
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record UploadTextBlobCommand(
        String directory,
        String filename,
        String content,
        String contentType,
        Map<String, String> userMetadata
) {
    public UploadTextBlobCommand {
        userMetadata = (userMetadata == null || userMetadata.isEmpty())
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(userMetadata));
    }
}
