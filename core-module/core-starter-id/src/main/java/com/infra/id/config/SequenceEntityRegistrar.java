package com.infra.id.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.boot.autoconfigure.AutoConfigurationPackages;
import org.springframework.context.annotation.ImportBeanDefinitionRegistrar;
import org.springframework.core.type.AnnotationMetadata;

/**
 * 序號實體套件動態註冊器
 * <p>
 * <b>【架構定位】</b><br>
 * 實作 {@link ImportBeanDefinitionRegistrar}，在 Bean 定義註冊階段利用
 * {@link AutoConfigurationPackages#register(BeanDefinitionRegistry, String...)}，
 * 將 {@code com.infra.id.sequence.entity} 增量註冊到 Spring Boot 基礎套件清單中。<br>
 * <b>關鍵優點</b>：<br>
 * 不會像 {@code EntityScanPackages} 那樣觸發覆蓋邏輯（導致主應用的實體被排除），
 * 而是與主應用程式的基礎套件合併，讓 Hibernate 完整掃描到業務實體與基礎設施序號實體。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public class SequenceEntityRegistrar implements ImportBeanDefinitionRegistrar {

    private static final Logger log = LoggerFactory.getLogger(SequenceEntityRegistrar.class);

    @Override
    public void registerBeanDefinitions(AnnotationMetadata importingClassMetadata, BeanDefinitionRegistry registry) {
        log.info("===> [core-starter-id] SequenceEntityRegistrar: Registering package 'com.infra.id.sequence.entity' to AutoConfigurationPackages...");
        AutoConfigurationPackages.register(registry, "com.infra.id.sequence.entity");
        log.info("===> [core-starter-id] SequenceEntityRegistrar: Registration completed successfully.");
    }
}
