package com.blcpgt.sdk.id.config;

import org.springframework.boot.persistence.autoconfigure.EntityScan;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 啟用基礎設施資料庫取號序號表（Sequence Entity）掃描註解
 *
 * @author blcpgt
 * @since 1.0.0
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Inherited
@EntityScan(basePackages = {"com.blcpgt.sdk.id.infra.persistence.entity"})
public @interface EnableInfraSequence {
}
