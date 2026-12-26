package com.infra.s3blob.application.contract;

import java.io.IOException;
import java.io.InputStream;
import java.util.Objects;

/**
 * 串流下載結果 DTO（實作 {@link AutoCloseable} 供表現層安全串流輸出）
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public final class BlobStreamGottenResult implements AutoCloseable {

    private final BlobGottenResult metadata;
    private final InputStream inputStream;

    /**
     * 建構串流下載結果
     *
     * @param metadata    物件中繼資料
     * @param inputStream 物件資料串流
     */
    public BlobStreamGottenResult(BlobGottenResult metadata, InputStream inputStream) {
        this.metadata = Objects.requireNonNull(metadata, "metadata 不得為 null");
        this.inputStream = Objects.requireNonNull(inputStream, "inputStream 不得為 null");
    }

    /**
     * 取得物件中繼資料
     *
     * @return {@link BlobGottenResult}
     */
    public BlobGottenResult getMetadata() {
        return metadata;
    }

    /**
     * 取得物件資料串流
     *
     * @return {@link InputStream}
     */
    public InputStream getInputStream() {
        return inputStream;
    }

    /**
     * 關閉底層資料串流
     *
     * @throws IOException 關閉失敗時拋出
     */
    @Override
    public void close() throws IOException {
        inputStream.close();
    }
}
