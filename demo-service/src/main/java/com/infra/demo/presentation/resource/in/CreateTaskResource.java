package com.infra.demo.presentation.resource.in;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 建立任務請求載體 (Create Task Resource)
 * <p>
 * <b>【命名與分層規範】</b><br>
 * 遵循 AGENTS.md 規範：請求物件命名為 {@code V + N + Resource}。<br>
 * <b>純資料載體原則</b>：嚴禁在內部實作 {@code toCommand} 等轉換邏輯，交由 {@code TaskResourceAssembler} 負責。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Schema(description = "建立任務請求載體")
public record CreateTaskResource(
        @Schema(description = "任務標題", example = "完成基礎設施驗證測試", requiredMode = Schema.RequiredMode.REQUIRED)
        String title,

        @Schema(description = "任務詳細描述", example = "驗證 Nexus 私庫發號器、JPA 審計與雙 EDA 整合")
        String description
) {
}
