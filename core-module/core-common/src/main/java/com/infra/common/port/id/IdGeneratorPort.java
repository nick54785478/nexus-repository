package com.infra.common.port.id;

/**
 * 分散式唯一識別碼生成器 Port (Outbound Port)
 * <p>
 * <b>【架構定位】</b><br>
 * 本介面屬於 Clean Architecture 應用層對外要求之 Outbound Port，依循 {@code N + Ver + Port} 命名規範。
 * 專門負責產生無業務語意、全域唯一、趨勢遞增且可用於資料庫主鍵（Surrogate Key）之 64-bit 分散式長整數 ID。
 * 典型實作為雪花演算法（Snowflake）。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public interface IdGeneratorPort {

    /**
     * 取得下一個全域唯一的 64-bit 分散式識別碼
     *
     * @return 64 位元正長整數 ID
     */
    long nextId();

    /**
     * 取得包含指定字首前綴的唯一代碼字串 (例如 "ORD" -> "ORD1795874553370")
     *
     * @param prefix 代碼字首前綴，不可為空
     * @return 拼裝前綴與唯一 ID 之字串
     */
    String nextCode(String prefix);
}
