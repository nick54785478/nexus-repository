package com.infra.demo.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI 3 / Swagger 規格設定類別
 * <p>
 * <b>【架構定位】</b><br>
 * 遵循 AGENTS.md 規範：配置類一律置於專案根目錄下的 {@code config/} 套件中。<br>
 * 提供視覺化 API 控制台，供測試中台發號器、JPA 審計、Kafka 領域事件與 RabbitMQ 延遲調度。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI customOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Infra Project Nexus 私庫整合驗證與測試 API")
                        .version("1.0.0-SNAPSHOT")
                        .description("本測試服務專門用於驗證內部 Nexus 私有製品庫 (`http://localhost:8081`) 所發布之 " +
                                "blcpgt-infra-bom、blcpgt-infra-core、blcpgt-infra-starter-web、blcpgt-infra-starter-id、blcpgt-infra-starter-jpa、blcpgt-infra-starter-kafka、blcpgt-infra-starter-rabbitmq 與 blcpgt-infra-starter-redis。\n\n" +
                                "架構全面遵循 **DDD 領域驅動設計** 與 **六角形架構 (Ports & Adapters)** 規範。")
                        .contact(new Contact()
                                .name("Infra Architecture Team")
                                .email("infra-team@company.com"))
                        .license(new License()
                                .name("Apache 2.0")
                                .url("https://www.apache.org/licenses/LICENSE-2.0")));
    }
}
