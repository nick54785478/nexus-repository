package com.infra.demo.domain.task.aggregate.vo;

import java.io.Serializable;
import java.util.Objects;

/**
 * 任務業務連續單號值物件 (Task Number Value Object)
 * <p>
 * <b>【架構定位】</b><br>
 * 遵循 DDD 實質物件規範，封裝由 {@code SequenceGeneratorPort} 產生的單調連續業務單號（例如：{@code TSK-20261129-000001}）。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public final class TaskNo implements Serializable {

    private final String value;

    public TaskNo(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("TaskNo 業務單號不得為空！");
        }
        this.value = value.trim();
    }

    public static TaskNo of(String value) {
        return new TaskNo(value);
    }

    public String getValue() {
        return value;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        TaskNo taskNo = (TaskNo) o;
        return Objects.equals(value, taskNo.value);
    }

    @Override
    public int hashCode() {
        return Objects.hash(value);
    }

    @Override
    public String toString() {
        return value;
    }
}
