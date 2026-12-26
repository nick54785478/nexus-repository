package com.infra.redis.application.port.in;

import com.infra.redis.application.contract.RedisSdkStatusGottenResult;

/**
 * 查詢 Redis SDK 狀態用例契約 (Get Redis SDK Status UseCase — CQRS Query Side Inbound Port)
 * <p>
 * 遵循 AGENTS.md 規範 3-8：Inbound Port 採單一職責設計並以 {@code UseCase} 結尾。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public interface GetRedisSdkStatusUseCase {

    /**
     * 查詢當前裝配之 Redis SDK 配置屬性與四大 Port Adapter 類別狀態
     *
     * @return Redis SDK 狀態 DTO
     */
    RedisSdkStatusGottenResult get();
}
