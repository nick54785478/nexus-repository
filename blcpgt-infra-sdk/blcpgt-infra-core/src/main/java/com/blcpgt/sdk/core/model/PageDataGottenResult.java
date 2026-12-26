package com.blcpgt.sdk.core.model;

import java.io.Serializable;
import java.util.Collections;
import java.util.List;

/**
 * 通用分頁結果外殼
 * 100% 純 Java (JDK 21)
 */
public class PageDataGottenResult<T> implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 總筆數
     */
    private long total;

    /**
     * 當前頁碼 (從 1 或 0 開始，依業務約定)
     */
    private int page;

    /**
     * 每頁筆數
     */
    private int size;

    /**
     * 當前頁資料列表
     */
    private List<T> list;

    public PageDataGottenResult() {
        this.list = Collections.emptyList();
    }

    public PageDataGottenResult(long total, int page, int size, List<T> list) {
        this.total = total;
        this.page = page;
        this.size = size;
        this.list = list != null ? list : Collections.emptyList();
    }

    public static <T> PageDataGottenResult<T> of(long total, int page, int size, List<T> list) {
        return new PageDataGottenResult<>(total, page, size, list);
    }

    public long getTotal() {
        return total;
    }

    public void setTotal(long total) {
        this.total = total;
    }

    public int getPage() {
        return page;
    }

    public void setPage(int page) {
        this.page = page;
    }

    public int getSize() {
        return size;
    }

    public void setSize(int size) {
        this.size = size;
    }

    public List<T> getList() {
        return list;
    }

    public void setList(List<T> list) {
        this.list = list;
    }
}
