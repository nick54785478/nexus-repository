package com.infra.demo.application.port.in.command;

/**
 * 建立任務命令物件 (Create Task Command)
 * <p>
 * 遵循 AGENTS.md 規範：{@code V + N + Command}。
 * </p>
 */
public record CreateTaskCommand(String title, String description) {
}
