package com.infra.s3blob.application.port.in;

import com.infra.s3blob.application.contract.GeneratePresignedDownloadCommand;
import com.infra.s3blob.application.contract.GeneratePresignedUploadCommand;
import com.infra.s3blob.application.contract.PresignedUrlGottenResult;

/**
 * 簽發預簽名網址入站用例埠 (Inbound Port — 遵循 AGENTS.md 3-8: ...UseCase)
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public interface GeneratePresignedUrlUseCase {

    /**
     * 簽發短期下載預簽名網址
     *
     * @param command 下載預簽名命令
     * @return 預簽名網址結果
     */
    PresignedUrlGottenResult presignDownload(GeneratePresignedDownloadCommand command);

    /**
     * 簽發前端直傳 PUT 預簽名網址
     *
     * @param command 直傳預簽名命令
     * @return 預簽名網址結果
     */
    PresignedUrlGottenResult presignUpload(GeneratePresignedUploadCommand command);
}
