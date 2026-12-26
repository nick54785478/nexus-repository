package com.blcpgt.sdk.s3blob.application.exception;

import com.blcpgt.sdk.core.exception.BaseException;
import com.blcpgt.sdk.core.exception.CommonErrorCode;

/**
 * 底層物件儲存存取異常 (Blob Storage Exception — HTTP 503)
 * <p>
 * <b>【架構定位】</b><br>
 * 繼承純 Java 核心契約 {@link BaseException}，封裝 S3 網路逾時、憑證簽章錯誤、分片上傳失敗或底層 I/O 異常，
 * 避免將供應商 SDK 例外（如 AWS {@code S3Exception}）直接洩漏至業務應用層。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
public class BlobStorageException extends BaseException {

    /**
     * 建立物件儲存存取異常
     *
     * @param message 異常說明訊息
     */
    public BlobStorageException(String message) {
        super(CommonErrorCode.SERVICE_UNAVAILABLE.getCode(), message);
    }

    /**
     * 建立含底層原因之物件儲存存取異常
     *
     * @param message 異常說明訊息
     * @param cause   底層原始異常
     */
    public BlobStorageException(String message, Throwable cause) {
        super(CommonErrorCode.SERVICE_UNAVAILABLE.getCode(), message);
        initCause(cause);
    }
}
