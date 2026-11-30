package com.infra.demo.application.port.in;

import com.infra.demo.application.port.in.query.GetTaskQuery;
import com.infra.demo.application.view.TaskGottenView;

/**
 * 查詢任務用例契約 (Get Task UseCase)
 * <p>
 * <b>【CQRS 架構定位】</b><br>
 * 遵循 AGENTS.md 規範：Inbound Port 一律以 {@code UseCase} 結尾。<br>
 * 作為 CQRS 讀取端契約 (Query Side Port)，接收 {@link GetTaskQuery} 並回傳專屬投影視圖 {@link TaskGottenView}。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public interface GetTaskUseCase {

    /**
     * 依任務識別碼查詢任務投影視圖
     *
     * @param query 查詢任務參數
     * @return 任務查詢投影視圖 (TaskGottenView)
     */
    TaskGottenView getById(GetTaskQuery query);
}
