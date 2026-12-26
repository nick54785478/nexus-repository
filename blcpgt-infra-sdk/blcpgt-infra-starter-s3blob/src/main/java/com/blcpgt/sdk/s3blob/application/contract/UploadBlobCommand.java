package com.blcpgt.sdk.s3blob.application.contract;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 上傳物件儲存命令載體 (Upload Blob Command — 純 Java 不可變契約)
 * <p>
 * <b>【架構定位】</b><br>
 * 嚴格零框架與零供應商 SDK 依賴（不含 {@code MultipartFile} 或 AWS {@code PutObjectRequest}），
 * 供業務層統一封裝串流或位元組陣列上傳參數。
 * </p>
 *
 * @param bucket        目標 Bucket 名稱（可為 {@code null} 或空白，將自動套用 {@code blcpgt.s3blob.default-bucket}）
 * @param objectKey     邏輯物件鍵名（不可為空，不得含 {@code ../}）
 * @param contentType   MIME 類型（可空，預設為 {@code application/octet-stream}）
 * @param contentLength 內容位元組長度（未知長度時請傳 {@code -1}，SDK 將自動切換 Multipart Upload）
 * @param inputStream   上傳資料串流，不可為 {@code null}
 * @param userMetadata  自訂物件中繼資料（不可變映射）
 * @author blcpgt
 * @since 1.0.0
 */
public record UploadBlobCommand(
        String bucket,
        String objectKey,
        String contentType,
        long contentLength,
        InputStream inputStream,
        Map<String, String> userMetadata
) {

    /**
     * 預設二進位 MIME 類型
     */
    public static final String DEFAULT_CONTENT_TYPE = "application/octet-stream";

    /**
     * 緊湊建構子：確保必要欄位與不可變中繼資料防禦性拷貝
     */
    public UploadBlobCommand {
        Objects.requireNonNull(inputStream, "inputStream 不得為 null");
        contentType = (contentType == null || contentType.isBlank()) ? DEFAULT_CONTENT_TYPE : contentType.trim();
        userMetadata = (userMetadata == null || userMetadata.isEmpty())
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(userMetadata));
    }

    /**
     * 以位元組陣列建立上傳命令（使用預設 Bucket）
     *
     * @param objectKey   邏輯物件鍵名
     * @param content     檔案位元組陣列
     * @param contentType MIME 類型
     * @return {@link UploadBlobCommand}
     */
    public static UploadBlobCommand ofBytes(String objectKey, byte[] content, String contentType) {
        return ofBytes(null, objectKey, content, contentType, Collections.emptyMap());
    }

    /**
     * 以位元組陣列建立完整上傳命令
     *
     * @param bucket       目標 Bucket 名稱（可為 {@code null}）
     * @param objectKey    邏輯物件鍵名
     * @param content      檔案位元組陣列
     * @param contentType  MIME 類型
     * @param userMetadata 自訂中繼資料
     * @return {@link UploadBlobCommand}
     */
    public static UploadBlobCommand ofBytes(
            String bucket,
            String objectKey,
            byte[] content,
            String contentType,
            Map<String, String> userMetadata) {
        Objects.requireNonNull(content, "content 位元組陣列不得為 null");
        return new UploadBlobCommand(
                bucket,
                objectKey,
                contentType,
                content.length,
                new ByteArrayInputStream(content),
                userMetadata
        );
    }

    /**
     * 以輸入串流建立上傳命令（使用預設 Bucket）
     *
     * @param objectKey     邏輯物件鍵名
     * @param inputStream   輸入串流
     * @param contentLength 內容長度（未知時傳 {@code -1}）
     * @param contentType   MIME 類型
     * @return {@link UploadBlobCommand}
     */
    public static UploadBlobCommand ofStream(
            String objectKey,
            InputStream inputStream,
            long contentLength,
            String contentType) {
        return new UploadBlobCommand(null, objectKey, contentType, contentLength, inputStream, Collections.emptyMap());
    }

    /**
     * 以輸入串流建立完整上傳命令
     *
     * @param bucket        目標 Bucket 名稱（可為 {@code null}）
     * @param objectKey     邏輯物件鍵名
     * @param inputStream   輸入串流
     * @param contentLength 內容長度（未知時傳 {@code -1}）
     * @param contentType   MIME 類型
     * @param userMetadata  自訂中繼資料
     * @return {@link UploadBlobCommand}
     */
    public static UploadBlobCommand ofStream(
            String bucket,
            String objectKey,
            InputStream inputStream,
            long contentLength,
            String contentType,
            Map<String, String> userMetadata) {
        return new UploadBlobCommand(bucket, objectKey, contentType, contentLength, inputStream, userMetadata);
    }
}
