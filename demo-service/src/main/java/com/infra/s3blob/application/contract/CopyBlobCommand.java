package com.infra.s3blob.application.contract;

/**
 * 伺服器端複製物件命令 (Command — 遵循 AGENTS.md 3-4: V + N + Command)
 *
 * @param sourceKey 來源物件鍵名
 * @param targetKey 目標物件鍵名
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record CopyBlobCommand(
        String sourceKey,
        String targetKey
) {
}
