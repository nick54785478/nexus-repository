package com.infra.demo.presentation.rest;

import com.blcpgt.sdk.id.application.port.IdGenerator;
import com.blcpgt.sdk.id.application.port.SequenceGenerator;
import com.infra.demo.application.dto.TaskGottenResult;
import com.infra.demo.application.port.in.CreateTaskUseCase;
import com.infra.demo.application.port.in.GetTaskUseCase;
import com.infra.demo.application.view.TaskGottenView;
import com.blcpgt.sdk.web.infra.advice.GlobalExceptionHandler;
import com.infra.demo.presentation.assembler.TaskResourceAssembler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
@DisplayName("Presentation REST 控制器單元測試")
class TaskControllerTest {

    private MockMvc taskMockMvc;
    private MockMvc idTestMockMvc;

    @Mock
    private CreateTaskUseCase createTaskUseCase;

    @Mock
    private GetTaskUseCase getTaskUseCase;

    @Mock
    private IdGenerator idGeneratorPort;

    @Mock
    private SequenceGenerator sequenceGeneratorPort;

    private final TaskResourceAssembler resourceAssembler = new TaskResourceAssembler();

    @BeforeEach
    void setUp() {
        TaskController taskController = new TaskController(
                createTaskUseCase,
                getTaskUseCase,
                resourceAssembler
        );
        IdGeneratorTestController idTestController = new IdGeneratorTestController(
                idGeneratorPort,
                sequenceGeneratorPort
        );

        taskMockMvc = MockMvcBuilders.standaloneSetup(taskController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        idTestMockMvc = MockMvcBuilders.standaloneSetup(idTestController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("POST /api/v1/tasks 建立任務成功回傳 201 與 TaskCreatedResource")
    void testCreateTaskEndpoint() throws Exception {
        TaskGottenResult result = new TaskGottenResult(
                1795874553370L,
                "TSK-20261129-000001",
                "測試標題",
                "測試描述",
                "PENDING",
                Instant.now(),
                null
        );
        when(createTaskUseCase.create(any())).thenReturn(result);

        String json = """
                {
                    "title": "測試標題",
                    "description": "測試描述"
                }
                """;

        taskMockMvc.perform(post("/api/v1/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.id").value(1795874553370L))
                .andExpect(jsonPath("$.data.taskNo").value("TSK-20261129-000001"))
                .andExpect(jsonPath("$.data.status").value("PENDING"));
    }

    @Test
    @DisplayName("GET /api/v1/tasks/{id} 查詢任務投影視圖成功回傳 200 與 TaskRetrievedResource")
    void testGetTaskByIdEndpoint() throws Exception {
        TaskGottenView view = new TaskGottenView(
                1001L,
                "TSK-20261130-000005",
                "查詢標題",
                "查詢描述",
                "COMPLETED",
                Instant.now(),
                Instant.now()
        );
        when(getTaskUseCase.getById(any())).thenReturn(view);

        taskMockMvc.perform(get("/api/v1/tasks/1001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.id").value(1001L))
                .andExpect(jsonPath("$.data.taskNo").value("TSK-20261130-000005"))
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));
    }

    @Test
    @DisplayName("GET /api/v1/id-test/snowflake/next-id 成功生成雪花 ID")
    void testNextSnowflakeIdEndpoint() throws Exception {
        when(idGeneratorPort.nextId()).thenReturn(1795874553370L);

        idTestMockMvc.perform(get("/api/v1/id-test/snowflake/next-id"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.type").value("SNOWFLAKE_LONG"))
                .andExpect(jsonPath("$.data.value").value("1795874553370"));
    }

    @Test
    @DisplayName("GET /api/v1/id-test/sequence/next-code 成功生成格式化業務單號")
    void testNextSequenceCodeEndpoint() throws Exception {
        when(sequenceGeneratorPort.nextCode("ORDER", "ORD", 6)).thenReturn("ORD-20261129-000001");

        idTestMockMvc.perform(get("/api/v1/id-test/sequence/next-code")
                        .param("key", "ORDER")
                        .param("prefix", "ORD")
                        .param("length", "6"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.type").value("DATABASE_SEQUENCE_FORMATTED_CODE"))
                .andExpect(jsonPath("$.data.value").value("ORD-20261129-000001"));
    }
}
