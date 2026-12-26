package com.infra.s3blob.application.contract;

/**
 * 串流下載物件請求 (Query — 遵循 AGENTS.md 3-5: V + N + Query)
 *
 * @param objectKey 目標物件鍵名
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record DownloadBlobQuery(String objectKey) {
}
