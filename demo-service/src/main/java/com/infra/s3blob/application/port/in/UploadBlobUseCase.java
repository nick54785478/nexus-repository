package com.infra.s3blob.application.port.in;

import com.infra.s3blob.application.contract.BlobGottenResult;
import com.infra.s3blob.application.contract.UploadStreamBlobCommand;
import com.infra.s3blob.application.contract.UploadTextBlobCommand;

/**
 * 上傳物件入站用例埠 (Inbound Port — 遵循 AGENTS.md 3-8: ...UseCase)
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public interface UploadBlobUseCase {

    /**
     * 上傳純文字／JSON 檔案
     *
     * @param command 純文字上傳命令
     * @return 上傳後物件中繼結果
     */
    BlobGottenResult uploadText(UploadTextBlobCommand command);

    /**
     * 上傳串流二進位檔案（大檔自動切換 S3 Multipart Upload）
     *
     * @param command 串流上傳命令
     * @return 上傳後物件中繼結果
     */
    BlobGottenResult uploadStream(UploadStreamBlobCommand command);
}
