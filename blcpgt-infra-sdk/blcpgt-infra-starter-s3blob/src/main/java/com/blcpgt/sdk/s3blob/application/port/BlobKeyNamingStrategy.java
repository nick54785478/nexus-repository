package com.blcpgt.sdk.s3blob.application.port;

/**
 * 物件鍵命名策略擴充點 (SDK SPI Port — 100% 純 Java)
 * <p>
 * <b>【架構定位】</b><br>
 * 負責將業務目錄與原始檔名轉換為安全、唯一且具分片均勻性的邏輯物件鍵（不含底層 {@code key-prefix}），
 * 下游微服務可註冊自訂 {@code BlobKeyNamingStrategy} Bean 覆蓋預設策略（例如改為接入雪花 ID 或多租戶編號）。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
public interface BlobKeyNamingStrategy {

    /**
     * 依業務目錄與原始檔名產生安全不重複之邏輯物件鍵
     *
     * @param directory        業務分類目錄（例如 {@code "invoices"}、{@code "avatars"}，可空）
     * @param originalFilename 原始檔案名稱（例如 {@code "訂單明細.pdf"}，可空）
     * @return 正規化後之安全邏輯物件鍵（例如 {@code "invoices/2026/12/27/a1b2c3d4e5f6.pdf"}）
     */
    String generateKey(String directory, String originalFilename);
}
