package com.blcpgt.sdk.core.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("PageDataGottenResult 分頁結果實體測試")
class PageDataGottenResultTest {

    @Test
    @DisplayName("預設建構子預設清單為空列表")
    void testDefaultConstructor() {
        PageDataGottenResult<String> result = new PageDataGottenResult<>();
        assertEquals(0L, result.getTotal());
        assertEquals(0, result.getPage());
        assertEquals(0, result.getSize());
        assertNotNull(result.getList());
        assertTrue(result.getList().isEmpty());
    }

    @Test
    @DisplayName("靜態工廠 of 正確初始化分頁資料")
    void testOfFactoryMethod() {
        List<String> items = List.of("A", "B", "C");
        PageDataGottenResult<String> result = PageDataGottenResult.of(100L, 1, 10, items);

        assertEquals(100L, result.getTotal());
        assertEquals(1, result.getPage());
        assertEquals(10, result.getSize());
        assertEquals(3, result.getList().size());
        assertEquals("A", result.getList().get(0));
    }

    @Test
    @DisplayName("Setter 與 Getter 正確讀寫")
    void testSettersAndGetters() {
        PageDataGottenResult<Integer> result = new PageDataGottenResult<>();
        result.setTotal(50L);
        result.setPage(2);
        result.setSize(20);
        result.setList(List.of(1, 2));

        assertEquals(50L, result.getTotal());
        assertEquals(2, result.getPage());
        assertEquals(20, result.getSize());
        assertEquals(2, result.getList().size());
    }
}
