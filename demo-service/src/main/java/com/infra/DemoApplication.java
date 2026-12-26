package com.infra;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 測試服務主啟動類別 (Demo Service Main Application)
 * <p>
 * <b>【架構定位】</b><br>
 * 置於共同根套件 {@code com.infra}，採用標準 Spring Boot 開箱即用哲學，
 * 無需額外標註 {@code scanBasePackages}、{@code @EntityScan} 或 {@code @EnableJpaRepositories}，
 * 即可自動掃描 {@code com.infra.demo}、{@code com.infra.rabbitmq} 與未來新增之所有 SDK 測試範例套件。<br>
 * 藉由 Spring Boot SPI ({@code AutoConfiguration.imports}) 自動裝配：
 * <ul>
 *   <li>{@code IdSdkAutoConfiguration} (雪花 ID 與基於 EntityManager 的 DB 悲觀行鎖取號)</li>
 *   <li>{@code JpaSdkAutoConfiguration} (JPA 自動審計與 BaseRepository)</li>
 *   <li>{@code KafkaSdkAutoConfiguration} (Kafka 事件發布與消費基底)</li>
 *   <li>{@code RabbitSdkAutoConfiguration} (RabbitMQ 雙協議延遲佇列發布器)</li>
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
