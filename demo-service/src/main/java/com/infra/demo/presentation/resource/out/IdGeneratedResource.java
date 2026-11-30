package com.infra.demo.presentation.resource.out;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 發號器測試產物響應載體 (Id Generated Resource)
 */
@Schema(description = "發號器生成結果載體")
public record IdGeneratedResource(
        @Schema(description = "發號類型 (SNOWFLAKE / SEQUENCE)")
        String type,

        @Schema(description = "生成的識別碼或單號值")
        String value,

        @Schema(description = "技術說明與特性備註")
        String note
) {
}
