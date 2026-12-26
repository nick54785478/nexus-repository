package com.blcpgt.sdk.id.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.boot.autoconfigure.AutoConfigurationPackages;
import org.springframework.context.annotation.ImportBeanDefinitionRegistrar;
import org.springframework.core.type.AnnotationMetadata;

/**
 * 序號實體套件動態註冊器（增量註冊 {@code com.blcpgt.sdk.id.infra.persistence.entity}，不覆蓋主應用掃描範圍）
 *
 * @author blcpgt
 * @since 1.0.0
 */
public class SequenceEntityRegistrar implements ImportBeanDefinitionRegistrar {

    private static final Logger log = LoggerFactory.getLogger(SequenceEntityRegistrar.class);

    @Override
    public void registerBeanDefinitions(AnnotationMetadata importingClassMetadata, BeanDefinitionRegistry registry) {
        log.info("===> [blcpgt-infra-starter-id] SequenceEntityRegistrar: Registering package 'com.blcpgt.sdk.id.infra.persistence.entity'...");
        AutoConfigurationPackages.register(registry, "com.blcpgt.sdk.id.infra.persistence.entity");
    }
}
