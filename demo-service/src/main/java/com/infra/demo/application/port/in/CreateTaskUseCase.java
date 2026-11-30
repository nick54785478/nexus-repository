package com.infra.demo.application.port.in;

import com.infra.demo.application.dto.TaskGottenResult;
import com.infra.demo.application.port.in.command.CreateTaskCommand;

/**
 * 建立任務用例契約 (Create Task UseCase)
 * <p>
 * 遵循 AGENTS.md 規範：Inbound Port 一律以 {@code UseCase} 結尾。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public interface CreateTaskUseCase {

    /**
     * 執行建立任務業務邏輯
     *
     * @param command 建立任務命令
     * @return 建立完成之任務結果 DTO
     */
    TaskGottenResult create(CreateTaskCommand command);
}
