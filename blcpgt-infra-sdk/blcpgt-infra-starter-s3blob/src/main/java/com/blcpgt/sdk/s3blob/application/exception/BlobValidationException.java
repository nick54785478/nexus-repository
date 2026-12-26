package com.blcpgt.sdk.s3blob.application.exception;

import com.blcpgt.sdk.core.exception.BaseException;
import com.blcpgt.sdk.core.exception.CommonErrorCode;

/**
 * 物件儲存參數與路徑校驗異常 (Blob Validation Exception — HTTP 400)
 * <p>
 * <b>【架構定位】</b><br>
 * 繼承純 Java 核心契約 {@link BaseException}，當物件鍵名為空、偵測到路徑穿越 ({@code ../})、
 * {@code downloadAsBytes} 超過記憶體防 OOM 上限或預簽名有效期不合法時拋出。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
public class BlobValidationException extends BaseException {

    /**
     * 建立物件儲存校驗失敗異常
     *
     * @param message 異常說明訊息
     */
    public BlobValidationException(String message) {
        super(CommonErrorCode.BAD_REQUEST.getCode(), message);
    }
}
