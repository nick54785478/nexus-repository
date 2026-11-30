package com.infra.demo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 測試服務主啟動類別 (Demo Service Main Application)
 * <p>
 * <b>【架構定位】</b><br>
 * 採用標準 Spring Boot 開箱即用哲學，無需額外標註任何 EntityScan 或 EnableJpaRepositories；<br>
 * 藉由 Spring Boot SPI (AutoConfiguration.imports) 自動裝配：
 * <ul>
 *   <li>{@code IdStarterAutoConfiguration} (雪花 ID 與基於 EntityManager 的 DB 悲觀行鎖取號)</li>
 *   <li>{@code JpaAuditAutoConfiguration} (JPA 自動審計與 BaseRepository)</li>
 *   <li>{@code KafkaStarterAutoConfiguration} (Kafka 雙 Publisher 適配器)</li>
 *   <li>{@code RabbitStarterAutoConfiguration} (RabbitMQ 延遲佇列發布器)</li>
 * </ul>
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@SpringBootApplication
public class DemoApplication {

    public static void main(String[] args) {
        SpringApplication.run(DemoApplication.class, args);
    }
}
