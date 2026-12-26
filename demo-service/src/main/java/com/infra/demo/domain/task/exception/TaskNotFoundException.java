package com.infra.demo.domain.task.exception;

import com.blcpgt.sdk.core.exception.BaseException;
import com.blcpgt.sdk.core.exception.CommonErrorCode;

/**
 * 任務不存在領域例外 (Task Not Found Domain Exception)
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public class TaskNotFoundException extends BaseException {

    public TaskNotFoundException(Long taskId) {
        super(CommonErrorCode.NOT_FOUND.getCode(), String.format("找不到指定之任務實體: TaskId=[%d]", taskId));
    }

    public TaskNotFoundException(String taskNo) {
        super(CommonErrorCode.NOT_FOUND.getCode(), String.format("找不到指定之任務實體: TaskNo=[%s]", taskNo));
    }
}
