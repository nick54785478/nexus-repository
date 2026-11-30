package com.infra.jpa.config;

import com.infra.common.port.audit.UserContextHolderPort;
import com.infra.jpa.adapter.DefaultUserContextAdapter;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

import java.util.Optional;

/**
 * JPA 自動審計與基礎設施自動裝配
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "infra.jpa.audit", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(InfraJpaProperties.class)
@EnableJpaAuditing(auditorAwareRef = "infraAuditorAware")
public class JpaAuditAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(UserContextHolderPort.class)
    public UserContextHolderPort userContextHolderPort() {
        return new DefaultUserContextAdapter();
    }

    @Bean
    @ConditionalOnMissingBean(name = "infraAuditorAware")
    public AuditorAware<String> infraAuditorAware(UserContextHolderPort userContextHolderPort) {
        return () -> Optional.ofNullable(userContextHolderPort.getCurrentUsername());
    }
}
