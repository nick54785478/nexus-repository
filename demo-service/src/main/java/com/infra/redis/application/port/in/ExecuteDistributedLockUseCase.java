package com.infra.redis.application.port.in;

import com.infra.redis.application.contract.DistributedLockExecutedResult;
import com.infra.redis.application.contract.ExecuteDistributedLockCommand;

/**
 * 執行分散式鎖示範用例契約 (Execute Distributed Lock UseCase — Inbound Port)
 * <p>
 * 遵循 AGENTS.md 規範 3-8：Inbound Port 採單一職責設計並以 {@code UseCase} 結尾。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public interface ExecuteDistributedLockUseCase {

    /**
     * 執行分散式鎖示範（支援 Watchdog 自動續期、顯式固定租約與公平鎖）
     *
     * @param command 分散式鎖示範命令
     * @return 分散式鎖執行結果 DTO
     */
    DistributedLockExecutedResult execute(ExecuteDistributedLockCommand command);
}
