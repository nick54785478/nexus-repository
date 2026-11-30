package com.infra.id.config;

import com.infra.common.port.id.IdGeneratorPort;
import com.infra.common.port.id.SequenceGeneratorPort;
import com.infra.id.sequence.adapter.DatabaseSequenceAdapter;
import com.infra.id.snowflake.SnowflakeIdGenerator;
import com.infra.id.snowflake.SnowflakeIdGeneratorAdapter;
import jakarta.persistence.EntityManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/**
 * 分散式 ID 與業務流水號發號器自動裝配類別
 * <p>
 * <b>【架構定位】</b><br>
 * 本配置類別遵循 Spring Boot 3.x / 4.x 之 {@link AutoConfiguration} 標準規範，
 * 自動導出 {@link IdGeneratorPort}（雪花演算法無狀態主鍵）與可選的 {@link SequenceGeneratorPort}（資料庫悲觀鎖業務流水號）。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@AutoConfiguration
@AutoConfigureAfter(name = {
        "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration",
        "org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration"
})
@EnableConfigurationProperties(InfraIdProperties.class)
@Import(SequenceEntityRegistrar.class)
public class IdStarterAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(IdStarterAutoConfiguration.class);

    public IdStarterAutoConfiguration() {
        log.info("===> [core-starter-id] IdStarterAutoConfiguration loaded.");
    }

    /**
     * 註冊雪花演算法分散式 ID 生成器適配器
     *
     * @param properties 外部化配置屬性 (支援顯式 workerId/datacenterId 或自適應 MAC/PID 指紋)
     * @return 具備高吞吐與執行緒安全之 {@link IdGeneratorPort}
     */
    @Bean
    @ConditionalOnMissingBean(IdGeneratorPort.class)
    public IdGeneratorPort idGeneratorPort(InfraIdProperties properties) {
        log.info("===> [core-starter-id] Initializing IdGeneratorPort (Snowflake)...");
        InfraIdProperties.SnowflakeProperties snowflakeProps = properties.getSnowflake();
        SnowflakeIdGenerator generator;

        if (snowflakeProps.getWorkerId() != null && snowflakeProps.getDatacenterId() != null) {
            generator = new SnowflakeIdGenerator(snowflakeProps.getWorkerId(), snowflakeProps.getDatacenterId());
        } else {
            generator = new SnowflakeIdGenerator();
        }

        IdGeneratorPort port = new SnowflakeIdGeneratorAdapter(generator);
        log.info("===> [core-starter-id] IdGeneratorPort (Snowflake) successfully initialized.");
        return port;
    }

    /**
     * 資料庫連續流水號取號配置 (僅在 Classpath 存在 JPA 且存在 EntityManagerFactory Bean 時裝配)
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "jakarta.persistence.EntityManagerFactory")
    @org.springframework.boot.autoconfigure.condition.ConditionalOnBean(jakarta.persistence.EntityManagerFactory.class)
    @ConditionalOnProperty(prefix = "infra.id.sequence", name = "enabled", havingValue = "true", matchIfMissing = true)
    static class DatabaseSequenceConfiguration {

        private static final Logger sequenceLog = LoggerFactory.getLogger(DatabaseSequenceConfiguration.class);

        public DatabaseSequenceConfiguration() {
            sequenceLog.info("===> [core-starter-id] DatabaseSequenceConfiguration loaded.");
        }

        @Bean
        @ConditionalOnMissingBean(SequenceGeneratorPort.class)
        public SequenceGeneratorPort sequenceGeneratorPort(jakarta.persistence.EntityManagerFactory entityManagerFactory, InfraIdProperties properties) {
            sequenceLog.info("===> [core-starter-id] Initializing SequenceGeneratorPort (DatabaseSequenceAdapter) with EntityManagerFactory: {}", entityManagerFactory);
            EntityManager entityManager = org.springframework.orm.jpa.SharedEntityManagerCreator.createSharedEntityManager(entityManagerFactory);
            SequenceGeneratorPort port = new DatabaseSequenceAdapter(entityManager, properties);
            sequenceLog.info("===> [core-starter-id] SequenceGeneratorPort successfully initialized.");
            return port;
        }
    }
}
