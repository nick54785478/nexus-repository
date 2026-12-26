package com.infra.demo.presentation.rest;

import com.blcpgt.sdk.core.model.ApiResponse;
import com.infra.demo.application.dto.TaskGottenResult;
import com.infra.demo.application.port.in.CreateTaskUseCase;
import com.infra.demo.application.port.in.GetTaskUseCase;
import com.infra.demo.application.port.in.command.CreateTaskCommand;
import com.infra.demo.application.port.in.query.GetTaskQuery;
import com.infra.demo.application.view.TaskGottenView;
import com.infra.demo.presentation.assembler.TaskResourceAssembler;
import com.infra.demo.presentation.resource.in.CreateTaskResource;
import com.infra.demo.presentation.resource.out.TaskCreatedResource;
import com.infra.demo.presentation.resource.out.TaskRetrievedResource;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 任務管理 REST 控制器 (Task REST Controller - Inbound Adapter)
 * <p>
 * <b>【CQRS 架構定位】</b><br>
 * 表現層驅動配接器，接收 HTTP 請求透過 Assembler 轉換為 Command/Query，
 * 分流呼叫 CQRS 寫入端用例 ({@link CreateTaskUseCase}) 與 CQRS 讀取端用例 ({@link GetTaskUseCase})，
 * 最終將回傳封裝為 {@link ApiResponse}。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Tag(name = "1. 任務核心業務 API (DDD & CQRS 整合驗證)", description = "雪花演算法、業務流水單號、JPA 自動審計、Kafka 領域事件非同步消費與 Direct DB Projection")
@RestController
@RequestMapping("/api/v1/tasks")
public class TaskController {

    private final CreateTaskUseCase createTaskUseCase;
    private final GetTaskUseCase getTaskUseCase;
    private final TaskResourceAssembler resourceAssembler;

    public TaskController(CreateTaskUseCase createTaskUseCase,
                          GetTaskUseCase getTaskUseCase,
                          TaskResourceAssembler resourceAssembler) {
        this.createTaskUseCase = createTaskUseCase;
        this.getTaskUseCase = getTaskUseCase;
        this.resourceAssembler = resourceAssembler;
    }

    @Operation(summary = "建立新任務", description = "觸發雪花演算法產生 ID、DB 取號鎖產生業務單號、JPA 儲存自動審計、並發布 TaskCreatedEvent 至 Kafka")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<TaskCreatedResource> createTask(@RequestBody CreateTaskResource request) {
        CreateTaskCommand command = resourceAssembler.toCommand(request);
        TaskGottenResult result = createTaskUseCase.create(command);
        TaskCreatedResource resource = resourceAssembler.toCreatedResource(result);
        return ApiResponse.success(resource);
    }

    @Operation(summary = "依 ID 查詢任務", description = "依任務 64 位元主鍵直接自資料庫投影取得任務視圖 (CQRS Direct DB Projection)")
    @GetMapping("/{id}")
    public ApiResponse<TaskRetrievedResource> getTaskById(@PathVariable("id") Long id) {
        TaskGottenView view = getTaskUseCase.getById(new GetTaskQuery(id));
        TaskRetrievedResource resource = resourceAssembler.toRetrievedResource(view);
        return ApiResponse.success(resource);
    }
}
