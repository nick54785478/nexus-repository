package com.infra.redis.application.contract;

/**
 * 執行分散式鎖示範命令 (Command — 遵循 AGENTS.md 3-4: V + N + Command)
 *
 * @param lockKey      業務邏輯鎖鍵名（留空時自動採用預設鍵）
 * @param holdMillis   模擬臨界區耗時（毫秒，方便實測併發搶鎖與 Watchdog 續期）
 * @param waitSeconds  搶鎖最長等待秒數（小於 0 或為 null 時採用預設配置）
 * @param fairLock     是否使用公平鎖模式（true = 先到先得公平鎖）
 * @param leaseSeconds 顯式固定租約秒數（為 null 或小於等於 0 時啟用 Redisson Watchdog 自動續期）
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public record ExecuteDistributedLockCommand(
        String lockKey,
        long holdMillis,
        Long waitSeconds,
        boolean fairLock,
        Long leaseSeconds
) {
}
