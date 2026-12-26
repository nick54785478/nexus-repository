package com.infra.s3blob.presentation.resource.out;

import java.time.Instant;
import java.util.Map;

/**
 * 預簽名網址簽發回應載體 (純資料載體 — 遵循 AGENTS.md 3-2: N + Ved + Resource)
 *
 * @param url             完整簽章後預簽名網址
 * @param httpMethod      允許 HTTP 方法（GET / PUT）
 * @param bucket          目標儲存桶
 * @param objectKey       目標物件鍵名
 * @param expiresAt       過期時間（UTC）
 * @param requiredHeaders 呼叫端必帶標頭
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record PresignedUrlCreatedResource(
        String url,
        String httpMethod,
        String bucket,
        String objectKey,
        Instant expiresAt,
        Map<String, String> requiredHeaders
) {
}
