package com.blcpgt.sdk.id.application.port;

/**
 * 分散式唯一識別碼生成器介面 (Public SDK API)
 * <p>
 * <b>【架構定位】</b><br>
 * 專門負責產生無業務語意、全域唯一、趨勢遞增且適用於資料庫主鍵（Surrogate Key）之 64-bit 分散式長整數 ID。<br>
 * 預設由 {@code SnowflakeIdGenerator} 自動裝配；下游專案僅需實作核心 {@link #nextId()} 即可覆蓋。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
public interface IdGenerator {

    /**
     * 取得下一個全域唯一的 64-bit 分散式識別碼 (核心方法)
     *
     * @return 64 位元正長整數 ID
     */
    long nextId();

    /**
     * 取得包含指定字首前綴的唯一代碼字串 (例如 "ORD" -> "ORD1795874553370")
     *
     * @param prefix 代碼字首前綴（可為 {@code null} 或空字串）
     * @return 拼裝前綴與唯一 ID 之字串
     */
    default String nextCode(String prefix) {
        String safePrefix = (prefix != null && !prefix.isBlank()) ? prefix.trim() : "";
        return safePrefix + nextId();
    }
}
