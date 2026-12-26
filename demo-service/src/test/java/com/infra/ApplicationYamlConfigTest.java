package com.infra;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 多模組 YAML 配置檔載入驗證測試
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@DisplayName("多模組 application-*.yml 配置檔驗證測試")
class ApplicationYamlConfigTest {

    private final YamlPropertySourceLoader loader = new YamlPropertySourceLoader();

    /**
     * Feature: 主配置與子模組 YAML 拆分正確性驗證
     * Scenario: Spring Boot 透過 YamlPropertySourceLoader 解析主檔、demo、rabbitmq 與 redis 子檔
     * Given classpath 下存在 application.yml、application-demo.yml、application-rabbitmq.yml 與 application-redis.yml
     * When 分別載入四份 YAML 配置檔
     * Then 四份配置檔皆應正確解析，且主檔啟用單一 Profile，各子檔包含所屬模組關鍵屬性
     */
    @Test
    @DisplayName("Feature: 多模組 YAML 配置 - Scenario: 主檔與 demo/rabbitmq/redis 子檔皆能正確解析並包含預期屬性")
    void shouldLoadModularYamlFilesSuccessfully() throws IOException {
        List<PropertySource<?>> mainSources = loader.load("main", new ClassPathResource("application.yml"));
        List<PropertySource<?>> demoSources = loader.load("demo", new ClassPathResource("application-demo.yml"));
        List<PropertySource<?>> rabbitSources = loader.load("rabbitmq", new ClassPathResource("application-rabbitmq.yml"));
        List<PropertySource<?>> redisSources = loader.load("redis", new ClassPathResource("application-redis.yml"));
        List<PropertySource<?>> s3BlobSources = loader.load("s3blob", new ClassPathResource("application-s3blob.yml"));

        assertThat(mainSources).hasSize(1);
        assertThat(String.valueOf(mainSources.getFirst().getProperty("spring.profiles.active")))
                .isNotBlank()
                .doesNotContain(",");
        assertThat(mainSources.getFirst().getProperty("spring.application.name")).isEqualTo("demo-service");
        assertThat(mainSources.getFirst().getProperty("spring.data.redis.host")).isEqualTo("${REDIS_HOST:localhost}");
        assertThat(mainSources.getFirst().getProperty("spring.data.redis.password")).isEqualTo("${REDIS_PASSWORD:0935}");
        assertThat(mainSources.getFirst().getProperty("blcpgt.redis.enabled")).isEqualTo(true);
        assertThat(mainSources.getFirst().getProperty("blcpgt.redis.key-prefix")).isEqualTo("demo-service");
        assertThat(mainSources.getFirst().getProperty("blcpgt.redis.lock.watchdog-timeout")).isEqualTo("30s");

        assertThat(demoSources).hasSize(1);
        assertThat(demoSources.getFirst().getProperty("demo.kafka.topics.task-events")).isEqualTo("task-events");
        assertThat(demoSources.getFirst().getProperty("blcpgt.id.sequence.enabled")).isEqualTo(true);
        assertThat(demoSources.getFirst().getProperty("spring.data.redis.password")).isEqualTo("${REDIS_PASSWORD:0935}");
        assertThat(demoSources.getFirst().getProperty("blcpgt.redis.enabled")).isEqualTo(true);

        assertThat(rabbitSources).hasSize(1);
        assertThat(rabbitSources.getFirst().getProperty("blcpgt.rabbitmq.enabled")).isEqualTo(true);
        assertThat(rabbitSources.getFirst().getProperty("blcpgt.rabbitmq.protocol")).isEqualTo("${BLCPGT_RABBITMQ_PROTOCOL:amqp-0-9-1}");
        assertThat(rabbitSources.getFirst().getProperty("blcpgt.rabbitmq.plugin-mode")).isEqualTo(false);
        assertThat(rabbitSources.getFirst().getProperty("spring.kafka.listener.auto-startup")).isEqualTo(false);
        assertThat(rabbitSources.getFirst().getProperty("spring.data.redis.password")).isEqualTo("${REDIS_PASSWORD:0935}");
        assertThat(rabbitSources.getFirst().getProperty("blcpgt.redis.enabled")).isEqualTo(true);

        assertThat(redisSources).hasSize(1);
        assertThat(redisSources.getFirst().getProperty("spring.data.redis.host")).isEqualTo("${REDIS_HOST:localhost}");
        assertThat(redisSources.getFirst().getProperty("spring.data.redis.password")).isEqualTo("${REDIS_PASSWORD:0935}");
        assertThat(redisSources.getFirst().getProperty("spring.kafka.listener.auto-startup")).isEqualTo(false);
        assertThat(redisSources.getFirst().getProperty("spring.rabbitmq.listener.simple.auto-startup")).isEqualTo(false);
        assertThat(redisSources.getFirst().getProperty("blcpgt.redis.enabled")).isEqualTo(true);
        assertThat(redisSources.getFirst().getProperty("redis.sample.default-flash-sale-stock")).isEqualTo(10);

        assertThat(s3BlobSources).hasSize(1);
        assertThat(s3BlobSources.getFirst().getProperty("spring.kafka.listener.auto-startup")).isEqualTo(false);
        assertThat(s3BlobSources.getFirst().getProperty("spring.rabbitmq.listener.simple.auto-startup")).isEqualTo(false);
        assertThat(s3BlobSources.getFirst().getProperty("blcpgt.s3blob.enabled")).isEqualTo(true);
        assertThat(s3BlobSources.getFirst().getProperty("blcpgt.s3blob.access-key")).isEqualTo("${S3_ACCESS_KEY:rustfsadmin}");
        assertThat(s3BlobSources.getFirst().getProperty("blcpgt.s3blob.secret-key")).isEqualTo("${S3_SECRET_KEY:rustfssecret123}");
        assertThat(s3BlobSources.getFirst().getProperty("blcpgt.s3blob.auto-create-bucket")).isEqualTo(true);
        assertThat(s3BlobSources.getFirst().getProperty("blcpgt.s3blob.checksum-when-required")).isEqualTo(true);
    }
}
