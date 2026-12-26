package com.blcpgt.sdk.s3blob.infra.support;

import com.blcpgt.sdk.s3blob.application.exception.BlobValidationException;

import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * S3 物件鍵正規化與路徑安全淨化元件 (Infrastructure Support — 非 Adapter)
 * <p>
 * <b>【架構職責】</b><br>
 * 負責所有物件鍵名與前綴之資安校驗與正規化處理：
 * <ul>
 *   <li>阻擋路徑穿越攻擊（例如 {@code ../}、{@code ..\} 與空位元組 {@code \0}）。</li>
 *   <li>統一斜線方向、移除前導／尾隨多餘斜線與壓縮重複斜線。</li>
 *   <li>套用微服務全域 {@code key-prefix} 命名空間隔離，並防止重複拼接前綴。</li>
 * </ul>
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
public class BlobKeySanitizer {

    private final String normalizedPrefix;

    /**
     * 建構物件鍵淨化與前綴解析器
     *
     * @param keyPrefix 全域命名空間前綴（允許 {@code null} 或空白，代表不附加前綴）
     */
    public BlobKeySanitizer(String keyPrefix) {
        this.normalizedPrefix = normalizeOptionalSegment(keyPrefix);
    }

    /**
     * 取得正規化後之全域命名空間前綴（無前綴時回傳空字串）
     *
     * @return 正規化前綴
     */
    public String getNormalizedPrefix() {
        return normalizedPrefix;
    }

    /**
     * 校驗、正規化邏輯物件鍵並拼接全域命名空間前綴（避免重複前綴）
     *
     * @param rawObjectKey 業務層傳入之邏輯物件鍵
     * @return 實際寫入 S3 之完整物件鍵
     */
    public String resolveFullKey(String rawObjectKey) {
        String cleanKey = sanitizeRequiredKey(rawObjectKey);
        if (normalizedPrefix.isEmpty()) {
            return cleanKey;
        }
        String prefixWithSlash = normalizedPrefix + "/";
        if (cleanKey.equals(normalizedPrefix) || cleanKey.startsWith(prefixWithSlash)) {
            return cleanKey;
        }
        return prefixWithSlash + cleanKey;
    }

    /**
     * 校驗並拼接列舉查詢前綴（允許傳入空字串以列舉當前服務命名空間內全部物件）
     *
     * @param rawPrefix 查詢前綴（可空）
     * @return 供 S3 {@code ListObjectsV2} 使用之實際前綴
     */
    public String resolveListPrefix(String rawPrefix) {
        String cleanPrefix = normalizeOptionalSegment(rawPrefix);
        if (normalizedPrefix.isEmpty()) {
            return cleanPrefix;
        }
        if (cleanPrefix.isEmpty()) {
            return normalizedPrefix + "/";
        }
        String prefixWithSlash = normalizedPrefix + "/";
        if (cleanPrefix.equals(normalizedPrefix) || cleanPrefix.startsWith(prefixWithSlash)) {
            return cleanPrefix;
        }
        return prefixWithSlash + cleanPrefix;
    }

    /**
     * 校驗必要物件鍵並回傳正規化結果（不含全域前綴）
     *
     * @param rawKey 原始物件鍵
     * @return 正規化後之安全物件鍵
     */
    public String sanitizeRequiredKey(String rawKey) {
        if (rawKey == null || rawKey.isBlank()) {
            throw new BlobValidationException("物件鍵名 (objectKey) 不得為空");
        }
        String normalized = normalizeOptionalSegment(rawKey);
        if (normalized.isEmpty()) {
            throw new BlobValidationException("物件鍵名 (objectKey) 正規化後不得為空");
        }
        return normalized;
    }

    /**
     * 校驗並正規化可選路徑片段，阻擋 {@code ..}、{@code .} 路徑穿越與控制字元
     *
     * @param rawSegment 原始路徑字串（可空）
     * @return 正規化路徑（空字串表示無路徑）
     */
    public String normalizeOptionalSegment(String rawSegment) {
        if (rawSegment == null || rawSegment.isBlank()) {
            return "";
        }
        if (rawSegment.indexOf('\0') >= 0) {
            throw new BlobValidationException("物件路徑不得包含非法空字元 (NUL)");
        }
        String unified = rawSegment.trim().replace('\\', '/');
        String[] parts = unified.split("/");
        for (String part : parts) {
            if (part.isEmpty()) {
                continue;
            }
            if ("..".equals(part) || ".".equals(part)) {
                throw new BlobValidationException("偵測到非法路徑穿越片段: [" + rawSegment + "]");
            }
        }
        return Arrays.stream(parts)
                .filter(segment -> !segment.isEmpty())
                .collect(Collectors.joining("/"));
    }
}
