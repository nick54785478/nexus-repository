package com.infra.s3blob.application.service;

import com.infra.s3blob.application.contract.BlobBatchDeletedResult;
import com.infra.s3blob.application.contract.BlobGottenResult;
import com.infra.s3blob.application.contract.CopyBlobCommand;
import com.infra.s3blob.application.contract.DeleteBatchBlobsCommand;
import com.infra.s3blob.application.contract.DeleteBlobCommand;
import com.infra.s3blob.application.contract.GeneratePresignedDownloadCommand;
import com.infra.s3blob.application.contract.GeneratePresignedUploadCommand;
import com.infra.s3blob.application.contract.PresignedUrlGottenResult;
import com.infra.s3blob.application.contract.UploadStreamBlobCommand;
import com.infra.s3blob.application.contract.UploadTextBlobCommand;
import com.infra.s3blob.application.port.in.CopyBlobUseCase;
import com.infra.s3blob.application.port.in.DeleteBlobUseCase;
import com.infra.s3blob.application.port.in.GeneratePresignedUrlUseCase;
import com.infra.s3blob.application.port.in.UploadBlobUseCase;
import com.infra.s3blob.application.port.out.S3BlobSampleGatewayPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * S3Blob Sample 命令應用服務 (CQRS Command Side — 遵循 AGENTS.md 3-9: {@code ...CommandService})
 * <p>
 * 實作全部寫入、刪除、複製與預簽名簽發入站用例，僅依賴出站閘道埠 {@link S3BlobSampleGatewayPort}。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Service
public class S3BlobSampleCommandService implements
        UploadBlobUseCase,
        CopyBlobUseCase,
        DeleteBlobUseCase,
        GeneratePresignedUrlUseCase {

    private static final Logger log = LoggerFactory.getLogger(S3BlobSampleCommandService.class);
    private static final String DEFAULT_TEXT_CONTENT_TYPE = "text/plain; charset=utf-8";

    private final S3BlobSampleGatewayPort gatewayPort;

    /**
     * 建構 S3Blob 命令應用服務
     *
     * @param gatewayPort 出站 S3Blob 閘道埠
     */
    public S3BlobSampleCommandService(S3BlobSampleGatewayPort gatewayPort) {
        this.gatewayPort = gatewayPort;
    }

    /**
     * 上傳純文字／JSON 檔案（透過命名策略產生安全物件鍵）
     *
     * @param command 純文字上傳命令
     * @return 上傳完成之中繼結果
     */
    @Override
    public BlobGottenResult uploadText(UploadTextBlobCommand command) {
        String safeDir = hasText(command.directory()) ? command.directory().trim() : "notes";
        String safeName = hasText(command.filename()) ? command.filename().trim() : "note.txt";
        String contentType = hasText(command.contentType()) ? command.contentType().trim() : DEFAULT_TEXT_CONTENT_TYPE;
        byte[] payload = (command.content() != null ? command.content() : "").getBytes(StandardCharsets.UTF_8);

        String logicalKey = gatewayPort.generateSafeKey(safeDir, safeName);
        BlobGottenResult result = gatewayPort.uploadBytes(logicalKey, payload, contentType, command.userMetadata());
        log.info("[S3Blob-Cmd] 純文字上傳成功: Bucket=[{}], Key=[{}], Size=[{}]",
                result.bucket(), result.objectKey(), result.size());
        return result;
    }

    /**
     * 上傳串流二進位檔案（大檔自動觸發 S3 Multipart Upload）
     *
     * @param command 串流上傳命令
     * @return 上傳完成之中繼結果
     */
    @Override
    public BlobGottenResult uploadStream(UploadStreamBlobCommand command) {
        String safeDir = hasText(command.directory()) ? command.directory().trim() : "uploads";
        String logicalKey = gatewayPort.generateSafeKey(safeDir, command.originalFilename());
        BlobGottenResult result = gatewayPort.uploadStream(
                logicalKey,
                command.inputStream(),
                command.contentLength(),
                command.contentType(),
                command.userMetadata()
        );
        log.info("[S3Blob-Cmd] 串流檔案上傳成功: Bucket=[{}], Key=[{}], Size=[{}]",
                result.bucket(), result.objectKey(), result.size());
        return result;
    }

    /**
     * 執行伺服器端物件複製
     *
     * @param command 複製命令
     * @return 複製後目標物件中繼結果
     */
    @Override
    public BlobGottenResult copy(CopyBlobCommand command) {
        BlobGottenResult result = gatewayPort.copy(command.sourceKey(), command.targetKey());
        log.info("[S3Blob-Cmd] 伺服器端複製完成: Source=[{}] -> Target=[{}]", command.sourceKey(), result.objectKey());
        return result;
    }

    /**
     * 刪除單一物件
     *
     * @param command 單筆刪除命令
     */
    @Override
    public void delete(DeleteBlobCommand command) {
        gatewayPort.delete(command.objectKey());
        log.info("[S3Blob-Cmd] 已刪除物件: Key=[{}]", command.objectKey());
    }

    /**
     * 批次刪除多個物件
     *
     * @param command 批次刪除命令
     * @return 批次刪除統計結果
     */
    @Override
    public BlobBatchDeletedResult deleteBatch(DeleteBatchBlobsCommand command) {
        long deleted = gatewayPort.deleteBatch(command.objectKeys());
        log.info("[S3Blob-Cmd] 批次刪除完成: Requested=[{}], Deleted=[{}]", command.objectKeys().size(), deleted);
        return new BlobBatchDeletedResult(command.objectKeys().size(), deleted);
    }

    /**
     * 簽發短期下載預簽名網址
     *
     * @param command 下載預簽名命令
     * @return 預簽名網址結果
     */
    @Override
    public PresignedUrlGottenResult presignDownload(GeneratePresignedDownloadCommand command) {
        Duration expiry = toOptionalDuration(command.expirySeconds());
        return gatewayPort.presignDownload(command.objectKey(), expiry, command.downloadFilename());
    }

    /**
     * 簽發前端直傳 PUT 預簽名網址（先以命名策略產生安全鍵名）
     *
     * @param command 直傳預簽名命令
     * @return 預簽名網址結果
     */
    @Override
    public PresignedUrlGottenResult presignUpload(GeneratePresignedUploadCommand command) {
        String safeDir = hasText(command.directory()) ? command.directory().trim() : "direct-uploads";
        String logicalKey = gatewayPort.generateSafeKey(safeDir, command.originalFilename());
        Duration expiry = toOptionalDuration(command.expirySeconds());
        return gatewayPort.presignUpload(logicalKey, command.contentType(), expiry);
    }

    /**
     * 將選填秒數轉為 {@link Duration}（空值回傳 {@code null} 以交由 SDK 採用預設期限）
     *
     * @param seconds 有效秒數（可空）
     * @return {@link Duration} 或 {@code null}
     */
    private Duration toOptionalDuration(Long seconds) {
        return seconds != null ? Duration.ofSeconds(seconds) : null;
    }

    /**
     * 判斷字串是否包含非空白內容
     *
     * @param text 待檢查字串
     * @return 是否有文字
     */
    private boolean hasText(String text) {
        return text != null && !text.isBlank();
    }
}
