package com.infra.demo.application.port.in.command;

import java.io.Serializable;

/**
 * 完成任務命令 (Complete Task Command)
 * <p>
 * <b>【CQRS 命名與架構規範】</b><br>
 * 遵循 AGENTS.md 規範：{@code V + N + Command}。<br>
 * 作為 CQRS 寫入模型 (Command Side) 的變更指令，攜帶執行任務完成所需的識別資訊。
 * </p>
 *
 * @param taskId 目標任務 64 位元技術主鍵 (雪花 ID)
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record CompleteTaskCommand(
        Long taskId
) implements Serializable {

    public CompleteTaskCommand {
        if (taskId == null) {
            throw new IllegalArgumentException("任務 ID 不得為空！");
        }
    }
}
