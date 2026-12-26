package com.blcpgt.sdk.s3blob.application.exception;

import com.blcpgt.sdk.core.exception.BaseException;
import com.blcpgt.sdk.core.exception.CommonErrorCode;

/**
 * 目標物件不存在異常 (Blob Not Found Exception — HTTP 404)
 * <p>
 * <b>【架構定位】</b><br>
 * 繼承純 Java 核心契約 {@link BaseException}，當下載或複製之目標 S3 物件不存在 ({@code NoSuchKey}) 時拋出；
 * 下游若引入 {@code blcpgt-infra-starter-web} 將自動映射為標準 HTTP {@code 404 Not Found}。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
public class BlobNotFoundException extends BaseException {

    private final String bucket;
    private final String objectKey;

    /**
     * 建立物件不存在異常
     *
     * @param bucket    目標 Bucket 名稱
     * @param objectKey 目標物件鍵名
     */
    public BlobNotFoundException(String bucket, String objectKey) {
        super(CommonErrorCode.NOT_FOUND.getCode(),
                "找不到目標儲存物件: bucket=[" + bucket + "], objectKey=[" + objectKey + "]");
        this.bucket = bucket;
        this.objectKey = objectKey;
    }

    /**
     * 建立含底層原因之物件不存在異常
     *
     * @param bucket    目標 Bucket 名稱
     * @param objectKey 目標物件鍵名
     * @param cause     底層原始異常
     */
    public BlobNotFoundException(String bucket, String objectKey, Throwable cause) {
        this(bucket, objectKey);
        initCause(cause);
    }

    /**
     * 取得目標 Bucket 名稱
     *
     * @return Bucket 名稱
     */
    public String getBucket() {
        return bucket;
    }

    /**
     * 取得目標物件鍵名
     *
     * @return 物件鍵名
     */
    public String getObjectKey() {
        return objectKey;
    }
}
