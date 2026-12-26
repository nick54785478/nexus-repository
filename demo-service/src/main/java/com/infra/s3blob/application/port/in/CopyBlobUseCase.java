package com.infra.s3blob.application.port.in;

import com.infra.s3blob.application.contract.BlobGottenResult;
import com.infra.s3blob.application.contract.CopyBlobCommand;

/**
 * 伺服器端複製物件入站用例埠 (Inbound Port — 遵循 AGENTS.md 3-8: ...UseCase)
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public interface CopyBlobUseCase {

    /**
     * 執行伺服器端物件複製
     *
     * @param command 複製命令
     * @return 目標物件中繼結果
     */
    BlobGottenResult copy(CopyBlobCommand command);
}
