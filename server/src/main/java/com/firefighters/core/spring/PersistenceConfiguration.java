package com.firefighters.core.spring;

import java.util.Optional;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jdbc.core.convert.JdbcCustomConversions;
import org.springframework.data.jdbc.core.mapping.JdbcMappingContext;
import org.springframework.data.jdbc.repository.config.JdbcConfiguration;
import org.springframework.data.relational.RelationalManagedTypes;
import org.springframework.data.relational.core.mapping.NamingStrategy;

/**
 * Configures JDBC mapping to match the unquoted identifiers used by Flyway in H2 and PostgreSQL.
 */
@Configuration(proxyBeanMethods = false)
public class PersistenceConfiguration {
    @Bean
    JdbcMappingContext jdbcMappingContext(RelationalManagedTypes types, JdbcCustomConversions conversions,
            Optional<NamingStrategy> namingStrategy) {
        var context = JdbcConfiguration.createMappingContext(types, conversions, namingStrategy.orElse(null));
        // Match the existing unquoted Flyway identifiers across database dialects.
        context.setForceQuote(false);
        return context;
    }
}
