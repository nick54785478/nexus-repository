package com.blcpgt.sdk.id.infra.adapter;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("SnowflakeIdGenerator 雪花演算法核心工具測試")
class SnowflakeIdGeneratorTest {

    @Test
    @DisplayName("自適應建構子能正確產生大於 0 之唯一 ID")
    void testAdaptiveConstructor() {
        SnowflakeIdGenerator generator = new SnowflakeIdGenerator();
        assertTrue(generator.getWorkerId() >= 0 && generator.getWorkerId() <= 31);
        assertTrue(generator.getDatacenterId() >= 0 && generator.getDatacenterId() <= 31);

        long id1 = generator.nextId();
        long id2 = generator.nextId();

        assertTrue(id1 > 0);
        assertTrue(id2 > 0);
        assertTrue(id2 > id1, "連續產生的 ID 在時間推進下應嚴格單調遞增");
    }

    @Test
    @DisplayName("顯式指定合法 workerId 與 datacenterId")
    void testExplicitConstructorValid() {
        SnowflakeIdGenerator generator = new SnowflakeIdGenerator(5L, 10L);
        assertEquals(5L, generator.getWorkerId());
        assertEquals(10L, generator.getDatacenterId());

        long id = generator.nextId();
        assertTrue(id > 0);
    }

    @Test
    @DisplayName("顯式指定超出範圍之 workerId 或 datacenterId 應拋出 IllegalArgumentException")
    void testExplicitConstructorInvalid() {
        assertThrows(IllegalArgumentException.class, () -> new SnowflakeIdGenerator(32L, 0L));
        assertThrows(IllegalArgumentException.class, () -> new SnowflakeIdGenerator(-1L, 0L));
        assertThrows(IllegalArgumentException.class, () -> new SnowflakeIdGenerator(0L, 32L));
        assertThrows(IllegalArgumentException.class, () -> new SnowflakeIdGenerator(0L, -1L));
    }

    @Test
    @DisplayName("高並發多線程發號測試：確保百萬級或千級發號絕對零碰撞")
    void testConcurrentNextIdNoCollision() throws InterruptedException {
        SnowflakeIdGenerator generator = new SnowflakeIdGenerator(1L, 1L);
        int threadCount = 20;
        int idsPerThread = 500;
        Set<Long> generatedIds = ConcurrentHashMap.newKeySet();

        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch latch = new CountDownLatch(threadCount);

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try {
                    for (int j = 0; j < idsPerThread; j++) {
                        generatedIds.add(generator.nextId());
                    }
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await();
        executor.shutdown();

        assertEquals(threadCount * idsPerThread, generatedIds.size(), "高並發多執行緒下產生的 ID 集合大小必須等於總生成次數，無任何衝突重複");
    }
}
