package com.blcpgt.sdk.jpa.infra.persistence.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.repository.NoRepositoryBean;

/**
 * 通用 Repository 基類
 * 同時繼承 JpaRepository 與 JpaSpecificationExecutor (支援動態條件查詢與分頁)
 *
 * @param <T>  實體型態
 * @param <ID> 主鍵型態
 */
@NoRepositoryBean
public interface BaseRepository<T, ID> extends JpaRepository<T, ID>, JpaSpecificationExecutor<T> {
}
