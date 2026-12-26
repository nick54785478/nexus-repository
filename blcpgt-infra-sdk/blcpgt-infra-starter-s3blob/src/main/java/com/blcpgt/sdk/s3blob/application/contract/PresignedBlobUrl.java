package com.blcpgt.sdk.s3blob.application.contract;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 預簽名存取網址契約 (Presigned Blob URL — 純 Java 不可變 Record)
 *
 * @param url             完整簽章後之可存取網址（依 {@code public-endpoint} 或 {@code endpoint} 簽發）
 * @param httpMethod      允許使用之 HTTP 方法（例如 {@code GET} 或 {@code PUT}）
 * @param bucket          目標儲存桶名稱
 * @param objectKey       目標物件鍵名
 * @param expiresAt       簽章到期時間（UTC）
 * @param requiredHeaders 呼叫端（如瀏覽器或 App）於發送請求時必須攜帶之 HTTP 標頭（例如直傳時之 {@code Content-Type}）
 * @author blcpgt
 * @since 1.0.0
 */
public record PresignedBlobUrl(
        String url,
        String httpMethod,
        String bucket,
        String objectKey,
        Instant expiresAt,
        Map<String, String> requiredHeaders
) {

    /**
     * 緊湊建構子：確保必要標頭為不可變映射
     */
    public PresignedBlobUrl {
        requiredHeaders = (requiredHeaders == null || requiredHeaders.isEmpty())
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(requiredHeaders));
    }
}
