package com.infra.id.snowflake;

import com.infra.common.port.id.IdGeneratorPort;
import lombok.RequiredArgsConstructor;

/**
 * 分散式雪花演算法發號器適配器 (Snowflake IdGenerator Adapter)
 * <p>
 * <b>【架構定位】</b><br>
 * 本類別為 Secondary Adapter (Outbound Adapter)，實作 {@code core-common} 之 {@link IdGeneratorPort}。
 * 內部持有純 Java 實作之 {@link SnowflakeIdGenerator} 實例，負責向下游業務聚合根提供純 64-bit 分散式主鍵。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@RequiredArgsConstructor
public class SnowflakeIdGeneratorAdapter implements IdGeneratorPort {

    private final SnowflakeIdGenerator snowflakeIdGenerator;

    @Override
    public long nextId() {
        return snowflakeIdGenerator.nextId();
    }

    @Override
    public String nextCode(String prefix) {
        String safePrefix = (prefix != null && !prefix.isBlank()) ? prefix.trim() : "";
        return safePrefix + nextId();
    }
}
