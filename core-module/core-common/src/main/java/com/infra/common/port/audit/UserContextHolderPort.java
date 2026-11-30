package com.infra.common.port.audit;

/**
 * 使用者上下文持有者 Port 契約 (遵循 N+Ver+Port 命名規範: UserContext + Holder + Port)
 * 用於解耦 Spring Security / SecurityContextHolder / JWT / HTTP Header，獲取當前登入者資訊
 */
public interface UserContextHolderPort {

    /**
     * 取得當前操作者 ID
     */
    String getCurrentUserId();

    /**
     * 取得當前操作者帳號名稱
     */
    String getCurrentUsername();

    /**
     * 取得當前租戶 ID (支援多租戶系統)
     */
    String getCurrentTenantId();
}
