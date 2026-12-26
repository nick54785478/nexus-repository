package com.infra.demo.application.service;

import com.blcpgt.sdk.id.application.port.IdGenerator;
import com.blcpgt.sdk.id.application.port.SequenceGenerator;
import com.blcpgt.sdk.kafka.application.port.KafkaMessagePublisher;
import com.infra.demo.application.assembler.TaskDtoAssembler;
import com.infra.demo.application.dto.TaskGottenResult;
import com.infra.demo.application.port.in.CompleteTaskUseCase;
import com.infra.demo.application.port.in.CreateTaskUseCase;
import com.infra.demo.application.port.in.command.CompleteTaskCommand;
import com.infra.demo.application.port.in.command.CreateTaskCommand;
import com.infra.demo.application.port.out.TaskRepositoryPort;
import com.infra.demo.domain.task.aggregate.root.Task;
import com.infra.demo.domain.task.aggregate.vo.TaskId;
import com.infra.demo.domain.task.aggregate.vo.TaskNo;
import com.infra.demo.domain.task.event.TaskCreatedEvent;
import com.infra.demo.domain.task.exception.TaskNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 任務命令應用服務 (Task Command Service - CQRS Write Side)
 * <p>
 * <b>【CQRS 與六角架構定位】</b><br>
 * 遵循 AGENTS.md 規範 3-9：Inbound Adapter 於 CQRS 架構下命名為 {@code ... + CommandService}。<br>
 * 專門負責寫入端 (Write Side) 的用例實作，包含：
 * <ul>
 *   <li>{@link CreateTaskUseCase}：建立新任務（雪花 ID、取號鎖、JPA 儲存、Kafka 領域事件廣播）</li>
 *   <li>{@link CompleteTaskUseCase}：完成任務（推進聚合根狀態 PENDING -> COMPLETED，供 Kafka Consumer 非同步調用）</li>
 * </ul>
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Service
public class TaskCommandService implements CreateTaskUseCase, CompleteTaskUseCase {

    private static final Logger log = LoggerFactory.getLogger(TaskCommandService.class);

    private static final String SEQUENCE_KEY_TASK = "TASK";
    private static final String SEQUENCE_PREFIX_TASK = "TSK";
    private static final int SEQUENCE_LENGTH = 6;

    private final IdGenerator idGeneratorPort;
    private final SequenceGenerator sequenceGeneratorPort;
    private final TaskRepositoryPort taskRepositoryPort;
    private final KafkaMessagePublisher kafkaMessagePublisher;
    private final TaskDtoAssembler dtoAssembler;
    private final String taskEventsTopic;

    public TaskCommandService(IdGenerator idGeneratorPort,
                              SequenceGenerator sequenceGeneratorPort,
                              TaskRepositoryPort taskRepositoryPort,
                              KafkaMessagePublisher kafkaMessagePublisher,
                              TaskDtoAssembler dtoAssembler,
                              @Value("${demo.kafka.topics.task-events:task-events}") String taskEventsTopic) {
        this.idGeneratorPort = idGeneratorPort;
        this.sequenceGeneratorPort = sequenceGeneratorPort;
        this.taskRepositoryPort = taskRepositoryPort;
        this.kafkaMessagePublisher = kafkaMessagePublisher;
        this.dtoAssembler = dtoAssembler;
        this.taskEventsTopic = taskEventsTopic;
    }

    /**
     * 建立全新任務用例實作 (CQRS Command)
     */
    @Override
    @Transactional
    public TaskGottenResult create(CreateTaskCommand command) {
        // 1. 取得雪花分散式技術主鍵
        long rawSnowflakeId = idGeneratorPort.nextId();
        TaskId taskId = TaskId.of(rawSnowflakeId);

        // 2. 取得連續業務單號 (DB 悲觀排他鎖取號)
        String rawTaskNo = sequenceGeneratorPort.nextCode(SEQUENCE_KEY_TASK, SEQUENCE_PREFIX_TASK, SEQUENCE_LENGTH);
        TaskNo taskNo = TaskNo.of(rawTaskNo);

        // 3. 領域聚合根工廠實例化
        Task task = Task.create(taskId, taskNo, command.title(), command.description());

        // 4. 持久化至資料庫
        Task savedTask = taskRepositoryPort.save(task);

        // 5. 發布領域事件至 Kafka (以 taskNo 作為 targetId / Partition Key，由 Publisher 自動生成中繼資料並轉 JSON 投遞)
        TaskCreatedEvent domainEvent = new TaskCreatedEvent(
                savedTask.getId().getValue(),
                savedTask.getTaskNo().getValue(),
                savedTask.getTitle()
        );
        kafkaMessagePublisher.publish(taskEventsTopic, savedTask.getTaskNo().getValue(), domainEvent);

        log.info("[TaskCommandService] 任務建立成功並發布領域事件：TaskId=[{}], TaskNo=[{}], Version=[{}]",
                savedTask.getId().getValue(), savedTask.getTaskNo().getValue(), savedTask.getVersion());

        // 6. 透過 Assembler 轉換為純資料載體 DTO
        return dtoAssembler.toResult(savedTask);
    }

    /**
     * 完成任務用例實作 (CQRS Command - 供 Kafka Consumer 非同步調用完成最後一哩路)
     * <ol>
     *   <li>載入聚合根 (若不存在則拋出 TaskNotFoundException)</li>
     *   <li>觸發聚合內部領域行為：complete() 將狀態推進為 COMPLETED</li>
     *   <li>保存更新後的聚合狀態</li>
     * </ol>
     */
    @Override
    @Transactional
    public TaskGottenResult complete(CompleteTaskCommand command) {
        TaskId taskId = TaskId.of(command.taskId());
        Task task = taskRepositoryPort.findById(taskId)
                .orElseThrow(() -> new TaskNotFoundException(command.taskId()));

        // 執行領域內部狀態機流轉 (單次推進並遞增版本號)
        task.complete();

        Task updatedTask = taskRepositoryPort.save(task);
        log.info("[TaskCommandService] 任務狀態機流轉完成：TaskId=[{}], Status=[{}], CompletedAt=[{}], Version=[{}]",
                updatedTask.getId().getValue(), updatedTask.getStatus(), updatedTask.getCompletedAt(), updatedTask.getVersion());

        return dtoAssembler.toResult(updatedTask);
    }
}
