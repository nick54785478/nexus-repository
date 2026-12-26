package com.infra.redis.application.port.in;

import com.infra.redis.application.contract.FlashSaleSimulatedResult;
import com.infra.redis.application.contract.SimulateFlashSaleCommand;

/**
 * 高併發秒殺扣庫存模擬用例契約 (Simulate Flash Sale UseCase — Inbound Port)
 * <p>
 * 遵循 AGENTS.md 規範 3-8：Inbound Port 採單一職責設計並以 {@code UseCase} 結尾。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public interface SimulateFlashSaleUseCase {

    /**
     * 執行高併發秒殺扣庫存壓測（可切換有鎖／無鎖對比超賣防護效果，並持久化壓測紀錄）
     *
     * @param command 高併發秒殺模擬命令
     * @return 壓測統計結果 DTO
     */
    FlashSaleSimulatedResult simulate(SimulateFlashSaleCommand command);
}
