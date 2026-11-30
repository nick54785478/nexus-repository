package com.infra.id.config;

import org.springframework.boot.persistence.autoconfigure.EntityScan;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 啟用基礎設施資料庫取號序號表（Sequence Entity）掃描註解
 * <p>
 * <b>【架構定位】</b><br>
 * 當微服務需要使用 {@link com.infra.common.port.id.SequenceGeneratorPort} 連續業務流水號功能時，
 * 於 Spring Boot 啟動類或配置類標註此註解，即可自動掃描並載入 {@code Sequence} 實體。<br>
 * 本 Starter 採用 {@link jakarta.persistence.EntityManager} 進行悲觀鎖取號，不再強制啟用 {@code EnableJpaRepositories}，
 * 確保不會覆蓋下游業務微服務的 Spring Data JPA 自動掃描機制。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Inherited
@EntityScan(basePackages = {"com.infra.id.sequence.entity"})
public @interface EnableInfraSequence {
}
