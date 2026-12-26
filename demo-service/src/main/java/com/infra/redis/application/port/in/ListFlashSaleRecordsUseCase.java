package com.infra.redis.application.port.in;

import com.infra.redis.application.contract.FlashSaleRecordGottenResult;

import java.util.List;

/**
 * 查詢高併發秒殺壓測紀錄清單用例契約 (List Flash Sale Records UseCase — CQRS Query Side Inbound Port)
 * <p>
 * 遵循 AGENTS.md 規範 3-8：Inbound Port 採單一職責設計並以 {@code UseCase} 結尾。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public interface ListFlashSaleRecordsUseCase {

    /**
     * 查詢 JPA 資料庫記錄之最近高併發秒殺壓測歷史
     *
     * @return 秒殺壓測紀錄 DTO 清單
     */
    List<FlashSaleRecordGottenResult> list();
}
