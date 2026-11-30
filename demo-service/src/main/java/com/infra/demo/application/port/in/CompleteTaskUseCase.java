package com.infra.demo.application.port.in;

import com.infra.demo.application.dto.TaskGottenResult;
import com.infra.demo.application.port.in.command.CompleteTaskCommand;

/**
 * 完成任務用例契約 (Complete Task UseCase)
 * <p>
 * <b>【六角架構規範】</b><br>
 * 遵循 AGENTS.md 規範：Inbound Port 一律以 {@code UseCase} 結尾，位於 {@code application/port/in/}。<br>
 * 接收 {@link CompleteTaskCommand} 並回傳更新後之 {@link TaskGottenResult}。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public interface CompleteTaskUseCase {

    /**
     * 執行完成任務業務邏輯
     *
     * @param command 完成任務命令
     * @return 狀態更新完成之任務結果 DTO
     */
    TaskGottenResult complete(CompleteTaskCommand command);
}
