package com.infra.s3blob.presentation.resource.in;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * 批次刪除物件請求載體 (純資料載體 — 遵循 AGENTS.md 3-1: V + N + Resource)
 *
 * @param objectKeys 欲批次刪除之物件鍵清單
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Schema(description = "批次刪除多個物件請求參數")
public record DeleteBatchBlobsResource(
        @Schema(description = "欲刪除之物件鍵清單", example = "[\"notes/a.txt\",\"notes/b.txt\"]")
        List<String> objectKeys
) {
}
