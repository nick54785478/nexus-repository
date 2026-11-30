package com.infra.demo.presentation.assembler;

import com.infra.demo.application.dto.TaskGottenResult;
import com.infra.demo.application.port.in.command.CreateTaskCommand;
import com.infra.demo.application.view.TaskGottenView;
import com.infra.demo.presentation.resource.in.CreateTaskResource;
import com.infra.demo.presentation.resource.out.TaskCreatedResource;
import com.infra.demo.presentation.resource.out.TaskRetrievedResource;
import org.springframework.stereotype.Component;

/**
 * 表現層資源組裝器 (Task Resource Assembler)
 * <p>
 * <b>【架構定位】</b><br>
 * 遵循 AGENTS.md 規範：表現層與應用層的參數資料轉換（防腐層機制 ACL），一律交由獨立於 {@code resource/} 之外的 Assembler 負責。<br>
 * Resource 維持純資料載體，嚴禁於內部編寫 {@code toCommand}。
 * 同時負責版本號 {@code version} 的安全傳遞。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Component
public class TaskResourceAssembler {

    public CreateTaskCommand toCommand(CreateTaskResource resource) {
        return new CreateTaskCommand(resource.title(), resource.description());
    }

    public TaskCreatedResource toCreatedResource(TaskGottenResult result) {
        if (result == null) {
            return null;
        }
        return new TaskCreatedResource(
                result.id(),
                result.taskNo(),
                result.title(),
                result.status(),
                result.version() != null ? result.version() : 0,
                result.createdAt()
        );
    }

    public TaskRetrievedResource toRetrievedResource(TaskGottenView view) {
        if (view == null) {
            return null;
        }
        return new TaskRetrievedResource(
                view.id(),
                view.taskNo(),
                view.title(),
                view.description(),
                view.status(),
                view.version() != null ? view.version() : 0,
                view.createdAt(),
                view.completedAt()
        );
    }

    public TaskRetrievedResource toRetrievedResource(TaskGottenResult result) {
        if (result == null) {
            return null;
        }
        return new TaskRetrievedResource(
                result.id(),
                result.taskNo(),
                result.title(),
                result.description(),
                result.status(),
                result.version() != null ? result.version() : 0,
                result.createdAt(),
                result.completedAt()
        );
    }
}
