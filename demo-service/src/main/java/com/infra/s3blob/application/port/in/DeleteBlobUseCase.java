package com.infra.s3blob.application.port.in;

import com.infra.s3blob.application.contract.BlobBatchDeletedResult;
import com.infra.s3blob.application.contract.DeleteBatchBlobsCommand;
import com.infra.s3blob.application.contract.DeleteBlobCommand;

/**
 * 刪除物件入站用例埠 (Inbound Port — 遵循 AGENTS.md 3-8: ...UseCase)
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public interface DeleteBlobUseCase {

    /**
     * 刪除單一物件
     *
     * @param command 單筆刪除命令
     */
    void delete(DeleteBlobCommand command);

    /**
     * 批次刪除多個物件
     *
     * @param command 批次刪除命令
     * @return 批次刪除統計結果
     */
    BlobBatchDeletedResult deleteBatch(DeleteBatchBlobsCommand command);
}
