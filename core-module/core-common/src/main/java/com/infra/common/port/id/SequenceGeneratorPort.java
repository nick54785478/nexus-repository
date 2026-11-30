package com.infra.common.port.id;

/**
 * 業務連續流水號生成器 Port (Outbound Port)
 * <p>
 * <b>【架構定位】</b><br>
 * 本介面屬於 Clean Architecture 應用層對外要求之 Outbound Port，依循 {@code N + Ver + Port} 命名規範。
 * 專門負責產生具備強業務語意（Natural / Business Key）、嚴格單調連續（不跳號）且支援週期（如每日）歸零的業務編號。
 * 典型實作為基於關聯式資料庫悲觀排他鎖（{@code FOR UPDATE}）的取號表。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public interface SequenceGeneratorPort {

    /**
     * 取得指定業務類型的下一個連續流水號 (如 "ORDER", "INVOICE")
     *
     * @param sequenceKey 業務識別標識 (如 "ORDER_NO")
     * @return 遞增後的長整數序號 (如 1, 2, 3...)
     */
    long nextSequence(String sequenceKey);

    /**
     * 取得格式化後的業務編號 (例如: sequenceKey="ORDER", prefix="ORD", length=6 -> "ORD-20261128-000001")
     *
     * @param sequenceKey 業務識別標識
     * @param prefix      自訂前綴 (如 "ORD")
     * @param length      序號補零之目標長度 (如 6 位數補零為 000001)
     * @return 包含前綴、當前日期與補零序號之標準業務字串
     */
    String nextCode(String sequenceKey, String prefix, int length);
}
