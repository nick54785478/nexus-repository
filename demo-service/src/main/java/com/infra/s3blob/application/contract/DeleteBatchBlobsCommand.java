package com.infra.s3blob.application.contract;

import java.util.List;

/**
 * 批次刪除多個物件命令 (Command — 遵循 AGENTS.md 3-4: V + N + Command)
 *
 * @param objectKeys 欲批次刪除之物件鍵清單
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record DeleteBatchBlobsCommand(List<String> objectKeys) {
    public DeleteBatchBlobsCommand {
        objectKeys = objectKeys == null ? List.of() : List.copyOf(objectKeys);
    }
}
