package com.infra.jpa.adapter;

import com.infra.common.port.audit.UserContextHolderPort;

/**
 * 預設操作者上下文適配器 (實作 UserContextHolderPort)
 * 當微服務未提供客製化的 UserContextHolderPort 實作時，自動兜底返回系統預設值
 */
public class DefaultUserContextAdapter implements UserContextHolderPort {

    private static final String DEFAULT_SYSTEM_USER = "SYSTEM";
    private static final String DEFAULT_TENANT = "DEFAULT";

    @Override
    public String getCurrentUserId() {
        return DEFAULT_SYSTEM_USER;
    }

    @Override
    public String getCurrentUsername() {
        return DEFAULT_SYSTEM_USER;
    }

    @Override
    public String getCurrentTenantId() {
        return DEFAULT_TENANT;
    }
}
