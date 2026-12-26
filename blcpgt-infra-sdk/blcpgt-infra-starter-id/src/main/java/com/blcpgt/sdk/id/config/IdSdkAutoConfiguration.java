package com.blcpgt.sdk.id.config;

import com.blcpgt.sdk.id.application.port.IdGenerator;
import com.blcpgt.sdk.id.application.port.SequenceGenerator;
import com.blcpgt.sdk.id.infra.adapter.DatabaseSequenceGenerator;
import com.blcpgt.sdk.id.infra.adapter.SnowflakeIdGenerator;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.orm.jpa.SharedEntityManagerCreator;

/**
 * 分散式 ID 與業務流水號發號器 SDK 自動裝配入口 (Auto-Configuration Entrypoint)
 *
 * @author blcpgt
 * @since 1.0.0
 */
@AutoConfiguration
@AutoConfigureAfter(name = {
        "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration",
        "org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration"
})
@EnableConfigurationProperties(IdSdkProperties.class)
@Import(SequenceEntityRegistrar.class)
public class IdSdkAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(IdSdkAutoConfiguration.class);

    /**
     * 註冊雪花演算法分散式 ID 生成器 ({@link IdGenerator})
     *
     * @param properties 外部化配置屬性
     * @return {@link SnowflakeIdGenerator} 預設實作
     */
    @Bean
    @ConditionalOnMissingBean(IdGenerator.class)
    public IdGenerator idGenerator(IdSdkProperties properties) {
        IdSdkProperties.SnowflakeProperties snowflakeProps = properties.getSnowflake();
        SnowflakeIdGenerator generator;

        if (snowflakeProps.getWorkerId() != null && snowflakeProps.getDatacenterId() != null) {
            generator = new SnowflakeIdGenerator(snowflakeProps.getWorkerId(), snowflakeProps.getDatacenterId());
        } else {
            generator = new SnowflakeIdGenerator();
        }

        log.info("===> [blcpgt-infra-starter-id] IdGenerator (SnowflakeIdGenerator) initialized: workerId={}, datacenterId={}",
                generator.getWorkerId(), generator.getDatacenterId());
        return generator;
    }

    /**
     * 資料庫連續流水號取號配置 (僅在 Classpath 存在 JPA 且存在 EntityManagerFactory Bean 時裝配)
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "jakarta.persistence.EntityManagerFactory")
    @ConditionalOnBean(EntityManagerFactory.class)
    @ConditionalOnProperty(prefix = "blcpgt.id.sequence", name = "enabled", havingValue = "true", matchIfMissing = true)
    static class DatabaseSequenceConfiguration {

        private static final Logger sequenceLog = LoggerFactory.getLogger(DatabaseSequenceConfiguration.class);

        @Bean
        @ConditionalOnMissingBean(SequenceGenerator.class)
        public SequenceGenerator sequenceGenerator(EntityManagerFactory entityManagerFactory, IdSdkProperties properties) {
            EntityManager entityManager = SharedEntityManagerCreator.createSharedEntityManager(entityManagerFactory);
            sequenceLog.info("===> [blcpgt-infra-starter-id] SequenceGenerator (DatabaseSequenceGenerator) initialized.");
            return new DatabaseSequenceGenerator(entityManager, properties);
        }
    }
}
