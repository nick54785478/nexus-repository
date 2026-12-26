package com.infra.demo.presentation.rest;

import com.blcpgt.sdk.core.model.ApiResponse;
import com.blcpgt.sdk.id.application.port.IdGenerator;
import com.blcpgt.sdk.id.application.port.SequenceGenerator;
import com.infra.demo.presentation.resource.out.IdGeneratedResource;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 發號器切片專屬測試控制器 (Id Generator Test Controller)
 * <p>
 * <b>【架構定位】</b><br>
 * 直接注入並測試 {@code blcpgt-infra-starter-id} 的 {@link IdGenerator} 與 {@link SequenceGenerator}，
 * 供開發者與架構師即時對比無狀態雪花 ID 與有狀態 DB 流水號之差異。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Tag(name = "2. 發號器切片獨立測試 API (blcpgt-infra-starter-id 驗證)", description = "直接測試 Twitter 雪花演算法 (400萬+ TPS 純記憶體) 與資料庫悲觀鎖 (單調連續/每日歸零) 雙發號能力")
@RestController
@RequestMapping("/api/v1/id-test")
public class IdGeneratorTestController {

    private final IdGenerator idGeneratorPort;
    private final SequenceGenerator sequenceGeneratorPort;

    public IdGeneratorTestController(IdGenerator idGeneratorPort,
                                     SequenceGenerator sequenceGeneratorPort) {
        this.idGeneratorPort = idGeneratorPort;
        this.sequenceGeneratorPort = sequenceGeneratorPort;
    }

    @Operation(summary = "取得下一個雪花 64-bit ID", description = "透過 SnowflakeIdGenerator 純記憶體生成 64-bit 正整數唯一主鍵 (零資料庫依賴)")
    @GetMapping("/snowflake/next-id")
    public ApiResponse<IdGeneratedResource> nextSnowflakeId() {
        long id = idGeneratorPort.nextId();
        IdGeneratedResource resource = new IdGeneratedResource(
                "SNOWFLAKE_LONG",
                String.valueOf(id),
                "64-bit 分散式雪花演算法主鍵 (單機突破 400 萬 TPS，純記憶體運算，具備 NTP 5ms 回撥防禦)"
        );
        return ApiResponse.success(resource);
    }

    @Operation(summary = "取得帶前綴之雪花 Code", description = "格式如: PREFIX-1795874553370")
    @GetMapping("/snowflake/next-code")
    public ApiResponse<IdGeneratedResource> nextSnowflakeCode(
            @Parameter(description = "業務前綴", example = "ORD")
            @RequestParam(value = "prefix", defaultValue = "ORD") String prefix) {
        String code = idGeneratorPort.nextCode(prefix);
        IdGeneratedResource resource = new IdGeneratedResource(
                "SNOWFLAKE_PREFIX_CODE",
                code,
                "帶業務前綴之分散式雪花編碼"
        );
        return ApiResponse.success(resource);
    }

    @Operation(summary = "取得資料庫連續數值流水號", description = "透過 JPA 行級悲觀鎖 (SELECT FOR UPDATE) 取得連續、單調遞增且支援每日歸零之 Long 流水號")
    @GetMapping("/sequence/next")
    public ApiResponse<IdGeneratedResource> nextSequence(
            @Parameter(description = "業務類型代碼", example = "ORDER")
            @RequestParam(value = "key", defaultValue = "ORDER") String key) {
        long seq = sequenceGeneratorPort.nextSequence(key);
        IdGeneratedResource resource = new IdGeneratedResource(
                "DATABASE_SEQUENCE_LONG",
                String.valueOf(seq),
                "基於資料庫行級悲觀鎖之單調連續流水號 (零跳號，支援跨日自動原子歸零)"
        );
        return ApiResponse.success(resource);
    }

    @Operation(summary = "取得資料庫格式化業務單號", description = "格式如: BIZ-yyyyMMdd-000001 (如 ORD-20261129-000001)")
    @GetMapping("/sequence/next-code")
    public ApiResponse<IdGeneratedResource> nextSequenceCode(
            @Parameter(description = "業務類型代碼", example = "ORDER")
            @RequestParam(value = "key", defaultValue = "ORDER") String key,
            @Parameter(description = "單號前綴", example = "ORD")
            @RequestParam(value = "prefix", defaultValue = "ORD") String prefix,
            @Parameter(description = "流水號補零位數", example = "6")
            @RequestParam(value = "length", defaultValue = "6") int length) {
        String code = sequenceGeneratorPort.nextCode(key, prefix, length);
        IdGeneratedResource resource = new IdGeneratedResource(
                "DATABASE_SEQUENCE_FORMATTED_CODE",
                code,
                "格式化嚴格單調業務單號 (PREFIX-yyyyMMdd-SEQ)"
        );
        return ApiResponse.success(resource);
    }
}
