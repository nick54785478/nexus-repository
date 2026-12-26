package com.infra.s3blob.application.contract;

import java.io.InputStream;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 上傳串流二進位物件命令 (Command — 遵循 AGENTS.md 3-4: V + N + Command)
 *
 * @param directory        業務目錄分類（例如 {@code "attachments"}）
 * @param originalFilename 原始檔名
 * @param contentType      MIME 類型
 * @param contentLength    內容位元組長度（{@code -1} 表未知長度，觸發 S3 Multipart Upload）
 * @param inputStream      資料輸入串流
 * @param userMetadata     自訂中繼資料
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record UploadStreamBlobCommand(
        String directory,
        String originalFilename,
        String contentType,
        long contentLength,
        InputStream inputStream,
        Map<String, String> userMetadata
) {
    public UploadStreamBlobCommand {
        Objects.requireNonNull(inputStream, "inputStream 不得為 null");
        userMetadata = (userMetadata == null || userMetadata.isEmpty())
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(userMetadata));
    }
}
