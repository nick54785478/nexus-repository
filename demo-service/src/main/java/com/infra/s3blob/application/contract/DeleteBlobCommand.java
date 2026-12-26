package com.infra.s3blob.application.contract;

/**
 * 刪除單一物件命令 (Command — 遵循 AGENTS.md 3-4: V + N + Command)
 *
 * @param objectKey 欲刪除之物件鍵名
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record DeleteBlobCommand(String objectKey) {
}
