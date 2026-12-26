package com.infra.demo.domain.task.aggregate.vo;

import java.io.Serializable;
import java.util.Objects;

/**
 * 任務唯一標識值物件 (Task ID Value Object)
 * <p>
 * <b>【架構定位】</b><br>
 * 遵循 DDD 實質物件規範，由底層 {@code blcpgt-infra-starter-id} 之雪花演算法生成，封裝內部 64-bit 唯一標識。
 * 純 Java 實作，不可變且零外部依賴。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public final class TaskId implements Serializable {

    private final Long value;

    public TaskId(Long value) {
        if (value == null || value <= 0) {
            throw new IllegalArgumentException("TaskId 數值不得為空且必須為正整數！");
        }
        this.value = value;
    }

    public static TaskId of(Long value) {
        return new TaskId(value);
    }

    public Long getValue() {
        return value;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        TaskId taskId = (TaskId) o;
        return Objects.equals(value, taskId.value);
    }

    @Override
    public int hashCode() {
        return Objects.hash(value);
    }

    @Override
    public String toString() {
        return String.valueOf(value);
    }
}
