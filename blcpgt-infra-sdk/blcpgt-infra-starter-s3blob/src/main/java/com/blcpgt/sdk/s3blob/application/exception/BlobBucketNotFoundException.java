package com.blcpgt.sdk.s3blob.application.exception;

import com.blcpgt.sdk.core.exception.BaseException;
import com.blcpgt.sdk.core.exception.CommonErrorCode;

/**
 * 目標儲存桶 (Bucket) 不存在異常 (Blob Bucket Not Found Exception — HTTP 404)
 * <p>
 * <b>【架構定位】</b><br>
 * 繼承純 Java 核心契約 {@link BaseException}，當指定之 S3 Bucket 不存在且未啟用自動建桶時拋出。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
public class BlobBucketNotFoundException extends BaseException {

    private final String bucket;

    /**
     * 建立儲存桶不存在異常
     *
     * @param bucket 目標 Bucket 名稱
     */
    public BlobBucketNotFoundException(String bucket) {
        super(CommonErrorCode.NOT_FOUND.getCode(), "找不到目標儲存桶 (Bucket): [" + bucket + "]");
        this.bucket = bucket;
    }

    /**
     * 建立含底層原因之儲存桶不存在異常
     *
     * @param bucket 目標 Bucket 名稱
     * @param cause  底層原始異常
     */
    public BlobBucketNotFoundException(String bucket, Throwable cause) {
        this(bucket);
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
}
