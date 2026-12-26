package com.blcpgt.sdk.s3blob.application.contract;

import java.io.IOException;
import java.io.InputStream;
import java.util.Objects;

/**
 * 串流下載物件包裝 (Blob Object Stream — 實作 {@link AutoCloseable} 防止底層 HTTP 連線洩漏)
 * <p>
 * <b>【使用規範】</b><br>
 * 呼叫端必須搭配 {@code try-with-resources} 使用，確保讀取完畢後即刻關閉底層網路串流並歸還連線池：
 * <pre>{@code
 * try (BlobObjectStream stream = blobStorageOperator.download("invoices/2026/a.pdf")) {
 *     stream.getInputStream().transferTo(outputStream);
 * }
 * }</pre>
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
public final class BlobObjectStream implements AutoCloseable {

    private final BlobObjectMetadata metadata;
    private final InputStream inputStream;

    /**
     * 建立串流下載物件包裝
     *
     * @param metadata    物件中繼資料，不可為 {@code null}
     * @param inputStream 物件資料串流，不可為 {@code null}
     */
    public BlobObjectStream(BlobObjectMetadata metadata, InputStream inputStream) {
        this.metadata = Objects.requireNonNull(metadata, "metadata 不得為 null");
        this.inputStream = Objects.requireNonNull(inputStream, "inputStream 不得為 null");
    }

    /**
     * 取得物件中繼資料
     *
     * @return {@link BlobObjectMetadata}
     */
    public BlobObjectMetadata getMetadata() {
        return metadata;
    }

    /**
     * 取得底層資料讀取串流
     *
     * @return {@link InputStream}
     */
    public InputStream getInputStream() {
        return inputStream;
    }

    /**
     * 關閉底層資料串流並釋放連線資源
     *
     * @throws IOException 關閉串流失敗時拋出
     */
    @Override
    public void close() throws IOException {
        inputStream.close();
    }
}
