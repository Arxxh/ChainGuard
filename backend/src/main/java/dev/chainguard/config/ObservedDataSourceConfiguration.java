package dev.chainguard.config;

import com.zaxxer.hikari.HikariDataSource;
import dev.chainguard.service.ExecutionObservationService;
import net.ttddyy.dsproxy.support.ProxyDataSourceBuilder;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import javax.sql.DataSource;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(DataSourceProperties.class)
@ConditionalOnProperty(name = "chainguard.debug.enabled", havingValue = "true")
public class ObservedDataSourceConfiguration {
    @Bean
    @ConfigurationProperties("spring.datasource.hikari")
    HikariDataSource actualDataSource(DataSourceProperties properties) {
        return properties.initializeDataSourceBuilder().type(HikariDataSource.class).build();
    }

    @Bean
    @Primary
    DataSource dataSource(HikariDataSource actualDataSource, ExecutionObservationService observations) {
        return ProxyDataSourceBuilder.create(actualDataSource)
                .name("chainguard-postgres")
                .afterQuery((execution, queries) -> {
                    if (!observations.active()) {
                        return;
                    }
                    for (net.ttddyy.dsproxy.QueryInfo query : queries) {
                        String sql = query.getQuery().strip();
                        String text = execution.isSuccess()
                                ? "PostgreSQL ejecutó esta sentencia SQL."
                                : "La ejecución de esta sentencia SQL falló.";
                        // Query templates only: do not inspect parameters or result rows.
                        observations.event("SQL_EXECUTED", text, sql,
                                execution.getElapsedTime() * 1_000_000L, execution.isSuccess());
                    }
                })
                .build();
    }
}
