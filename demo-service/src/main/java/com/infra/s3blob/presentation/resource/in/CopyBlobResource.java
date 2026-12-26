package com.infra.s3blob.presentation.resource.in;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 伺服器端複製物件請求載體 (純資料載體 — 遵循 AGENTS.md 3-1: V + N + Resource)
 *
 * @param sourceKey 來源物件鍵名
 * @param targetKey 目標物件鍵名
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Schema(description = "伺服器端複製物件請求參數")
public record CopyBlobResource(
        @Schema(description = "來源物件鍵名", example = "notes/2026/12/27/sample.txt")
        String sourceKey,

        @Schema(description = "目標物件鍵名", example = "archive/2026/12/27/sample-copy.txt")
        String targetKey
) {
}
