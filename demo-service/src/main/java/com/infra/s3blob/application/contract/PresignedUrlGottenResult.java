package com.infra.s3blob.application.contract;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 預簽名網址簽發結果 DTO (純資料載體 — 遵循 AGENTS.md 3-6: N + Gotten + Result)
 *
 * @param url             完整簽章後預簽名網址
 * @param httpMethod      允許 HTTP 方法（GET / PUT）
 * @param bucket          目標儲存桶
 * @param objectKey       目標物件鍵
 * @param expiresAt       到期時間（UTC）
 * @param requiredHeaders 呼叫端必帶標頭
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record PresignedUrlGottenResult(
        String url,
        String httpMethod,
        String bucket,
        String objectKey,
        Instant expiresAt,
        Map<String, String> requiredHeaders
) {
    public PresignedUrlGottenResult {
        requiredHeaders = (requiredHeaders == null || requiredHeaders.isEmpty())
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(requiredHeaders));
    }
}
