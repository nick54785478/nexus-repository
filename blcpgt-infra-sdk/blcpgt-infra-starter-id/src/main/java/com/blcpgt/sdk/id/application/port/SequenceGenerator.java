package com.blcpgt.sdk.id.application.port;

/**
 * 業務連續流水號生成器介面 (Public SDK API)
 * <p>
 * <b>【架構定位】</b><br>
 * 專門負責產生具備強業務語意（Natural / Business Key）、嚴格單調連續（不跳號）且支援跨日自動歸零的業務編號。<br>
 * 預設由 {@code DatabaseSequenceGenerator}（基於 JPA 行級悲觀排他鎖）自動裝配。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
public interface SequenceGenerator {

    /**
     * 取得指定業務類型的下一個連續流水號 (如 "ORDER", "INVOICE")
     *
     * @param sequenceKey 業務識別標識 (如 "TASK")
     * @return 遞增後的長整數序號 (如 1, 2, 3...)
     */
    long nextSequence(String sequenceKey);

    /**
     * 取得格式化後的業務編號 (例如: sequenceKey="TASK", prefix="TSK", length=6 -> "TSK-20261130-000001")
     *
     * @param sequenceKey 業務識別標識
     * @param prefix      自訂前綴 (如 "TSK")
     * @param length      序號補零之目標長度 (如 6 位數補零為 000001)
     * @return 包含前綴、當前日期與補零序號之標準業務字串
     */
    String nextCode(String sequenceKey, String prefix, int length);
}
